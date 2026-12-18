package com.nata.scraper;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.MediaCodec;
import android.media.MediaCodecInfo;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaMuxer;

import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;

/**
 * Gabung foto diam + audio jadi MP4 di perangkat, untuk post foto
 * TikTok yang video gerak foto live-nya tidak tersedia dari jalur
 * mana pun (halaman web statusCode 10231 tanpa itemStruct; TikWM/
 * FreeAPI hanya memberi foto + file audio layar hitam).
 *
 * Video: H.264 baseline dari bitmap yang sama, 5 fps, sisi panjang
 * maks 1280, dimensi genap. Audio: track AAC disalin apa adanya
 * bila sumbernya AAC; format lain (mis. MP3) di-transcode ke AAC
 * supaya MP4-nya bisa dibuka WhatsApp/Galeri. Durasi mengikuti
 * audio, dibatasi 90 detik. Hasilnya jujur dilabeli pemanggil
 * sebagai foto + audio, bukan foto live gerak.
 */
public final class PhotoAudioMuxer {

    public interface Progress {
        /** @return false untuk membatalkan. */
        boolean onProgress(int percent, String stage);
    }

    private static final int FPS = 5;
    private static final long MAX_DURATION_US = 90_000_000L;
    private static final int MAX_LONG_SIDE = 1280;

    private PhotoAudioMuxer() {
    }

    private static final class Sample {
        final byte[] data;
        final long ptsUs;
        final int flags;

        Sample(byte[] data, long ptsUs, int flags) {
            this.data = data;
            this.ptsUs = ptsUs;
            this.flags = flags;
        }
    }

    private static final class Track {
        MediaFormat format;
        final List<Sample> samples = new ArrayList<>();
        long durationUs = 0;
    }

    public static void mux(File imageFile, File audioFile, File outFile,
                           Progress progress) throws IOException {
        Bitmap bitmap = decodeScaled(imageFile);
        try {
            Track audio = readAudio(audioFile, progress);
            if (audio.samples.isEmpty()) {
                throw new IOException("Audio tidak terbaca untuk digabung");
            }
            long durationUs = Math.min(
                    audio.durationUs > 0 ? audio.durationUs : 15_000_000L,
                    MAX_DURATION_US);
            Track video = encodeVideo(bitmap, durationUs, progress);
            writeMp4(outFile, video, audio, progress);
        } finally {
            bitmap.recycle();
        }
    }

    // ------------------------------------------------------------ bitmap

    private static Bitmap decodeScaled(File imageFile) throws IOException {
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(imageFile.getAbsolutePath(), bounds);
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            throw new IOException("Foto tidak terbaca untuk digabung");
        }
        int sample = 1;
        while (Math.max(bounds.outWidth, bounds.outHeight) / (sample * 2)
                >= MAX_LONG_SIDE) {
            sample *= 2;
        }
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inSampleSize = sample;
        Bitmap decoded = BitmapFactory.decodeFile(
                imageFile.getAbsolutePath(), options);
        if (decoded == null) {
            throw new IOException("Foto tidak terbaca untuk digabung");
        }
        int width = decoded.getWidth();
        int height = decoded.getHeight();
        int longSide = Math.max(width, height);
        if (longSide > MAX_LONG_SIDE) {
            float scale = (float) MAX_LONG_SIDE / longSide;
            width = Math.round(width * scale);
            height = Math.round(height * scale);
        }
        width = Math.max(16, width & ~1);
        height = Math.max(16, height & ~1);
        if (width == decoded.getWidth() && height == decoded.getHeight()) {
            return decoded;
        }
        Bitmap scaled = Bitmap.createScaledBitmap(decoded, width, height, true);
        if (scaled != decoded) decoded.recycle();
        return scaled;
    }

    /** Bitmap -> YUV420 planar (I420) sekali; frame-nya sama terus. */
    private static byte[] toI420(Bitmap bitmap) {
        int width = bitmap.getWidth();
        int height = bitmap.getHeight();
        int[] pixels = new int[width * height];
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height);
        byte[] yuv = new byte[width * height * 3 / 2];
        int yIndex = 0;
        int uIndex = width * height;
        int vIndex = uIndex + width * height / 4;
        for (int j = 0; j < height; j++) {
            for (int i = 0; i < width; i++) {
                int rgb = pixels[j * width + i];
                int r = (rgb >> 16) & 0xff;
                int g = (rgb >> 8) & 0xff;
                int b = rgb & 0xff;
                int y = ((66 * r + 129 * g + 25 * b + 128) >> 8) + 16;
                yuv[yIndex++] = (byte) clamp(y);
                if (j % 2 == 0 && i % 2 == 0) {
                    int u = ((-38 * r - 74 * g + 112 * b + 128) >> 8) + 128;
                    int v = ((112 * r - 94 * g - 18 * b + 128) >> 8) + 128;
                    yuv[uIndex++] = (byte) clamp(u);
                    yuv[vIndex++] = (byte) clamp(v);
                }
            }
        }
        return yuv;
    }

    private static int clamp(int value) {
        return Math.max(0, Math.min(255, value));
    }

    // ------------------------------------------------------------ video

    private static Track encodeVideo(Bitmap bitmap, long durationUs,
                                     Progress progress) throws IOException {
        int width = bitmap.getWidth();
        int height = bitmap.getHeight();
        byte[] frame = toI420(bitmap);
        MediaFormat format = MediaFormat.createVideoFormat(
                MediaFormat.MIMETYPE_VIDEO_AVC, width, height);
        format.setInteger(MediaFormat.KEY_COLOR_FORMAT,
                MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible);
        format.setInteger(MediaFormat.KEY_BIT_RATE, 900_000);
        format.setInteger(MediaFormat.KEY_FRAME_RATE, FPS);
        format.setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 2);
        format.setInteger(MediaFormat.KEY_PROFILE,
                MediaCodecInfo.CodecProfileLevel.AVCProfileBaseline);
        format.setInteger(MediaFormat.KEY_LEVEL,
                MediaCodecInfo.CodecProfileLevel.AVCLevel31);

        MediaCodec codec = MediaCodec.createEncoderByType(
                MediaFormat.MIMETYPE_VIDEO_AVC);
        Track track = new Track();
        try {
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
            codec.start();
            long frameDurationUs = 1_000_000L / FPS;
            int totalFrames = (int) Math.max(1,
                    (durationUs + frameDurationUs - 1) / frameDurationUs);
            int sent = 0;
            boolean inputDone = false;
            boolean outputDone = false;
            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            while (!outputDone) {
                if (!inputDone) {
                    int inputIndex = codec.dequeueInputBuffer(10_000);
                    if (inputIndex >= 0) {
                        if (sent >= totalFrames) {
                            codec.queueInputBuffer(inputIndex, 0, 0,
                                    durationUs,
                                    MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                            inputDone = true;
                        } else {
                            ByteBuffer input = codec.getInputBuffer(inputIndex);
                            input.clear();
                            fillImage(codec, inputIndex, frame, width, height,
                                    input);
                            codec.queueInputBuffer(inputIndex, 0,
                                    frame.length, sent * frameDurationUs, 0);
                            sent++;
                            if (progress != null && sent % FPS == 0
                                    && !progress.onProgress(
                                            40 + sent * 40 / totalFrames,
                                            "Membuat MP4 foto + audio")) {
                                throw new IOException("Dibatalkan");
                            }
                        }
                    }
                }
                int outputIndex = codec.dequeueOutputBuffer(info, 10_000);
                if (outputIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    track.format = codec.getOutputFormat();
                } else if (outputIndex >= 0) {
                    ByteBuffer output = codec.getOutputBuffer(outputIndex);
                    if (info.size > 0
                            && (info.flags
                                    & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                        byte[] data = new byte[info.size];
                        output.position(info.offset);
                        output.limit(info.offset + info.size);
                        output.get(data);
                        track.samples.add(new Sample(data,
                                info.presentationTimeUs, info.flags));
                    }
                    outputDone = (info.flags
                            & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0;
                    codec.releaseOutputBuffer(outputIndex, false);
                }
            }
        } finally {
            try { codec.stop(); } catch (Exception ignored) { }
            codec.release();
        }
        if (track.format == null || track.samples.isEmpty()) {
            throw new IOException("Encoder video tidak menghasilkan frame");
        }
        track.durationUs = durationUs;
        return track;
    }

    /**
     * Isi buffer input encoder dari frame I420, menghormati stride
     * Image bila tersedia; fallback tulis planar langsung.
     */
    private static void fillImage(MediaCodec codec, int inputIndex,
                                  byte[] frame, int width, int height,
                                  ByteBuffer fallback) {
        try {
            android.media.Image image = codec.getInputImage(inputIndex);
            if (image == null) throw new IllegalStateException("no image");
            android.media.Image.Plane[] planes = image.getPlanes();
            int ySize = width * height;
            copyPlane(planes[0], frame, 0, width, height);
            copyPlane(planes[1], frame, ySize, width / 2, height / 2);
            copyPlane(planes[2], frame, ySize + ySize / 4,
                    width / 2, height / 2);
        } catch (Exception e) {
            fallback.put(frame);
        }
    }

    private static void copyPlane(android.media.Image.Plane plane,
                                  byte[] source, int sourceOffset,
                                  int width, int height) {
        ByteBuffer buffer = plane.getBuffer();
        int rowStride = plane.getRowStride();
        int pixelStride = plane.getPixelStride();
        for (int row = 0; row < height; row++) {
            for (int col = 0; col < width; col++) {
                buffer.put(row * rowStride + col * pixelStride,
                        source[sourceOffset + row * width + col]);
            }
        }
    }

    // ------------------------------------------------------------ audio

    private static Track readAudio(File audioFile, Progress progress)
            throws IOException {
        MediaExtractor extractor = new MediaExtractor();
        try {
            extractor.setDataSource(audioFile.getAbsolutePath());
            int trackIndex = -1;
            MediaFormat format = null;
            for (int i = 0; i < extractor.getTrackCount(); i++) {
                MediaFormat candidate = extractor.getTrackFormat(i);
                String mime = candidate.getString(MediaFormat.KEY_MIME);
                if (mime != null && mime.startsWith("audio/")) {
                    trackIndex = i;
                    format = candidate;
                    break;
                }
            }
            if (trackIndex < 0 || format == null) {
                throw new IOException("File audio tidak punya track audio");
            }
            extractor.selectTrack(trackIndex);
            String mime = format.getString(MediaFormat.KEY_MIME);
            if (MediaFormat.MIMETYPE_AUDIO_AAC.equals(mime)) {
                return copyAudio(extractor, format, progress);
            }
            return transcodeAudio(extractor, format, progress);
        } finally {
            extractor.release();
        }
    }

    private static Track copyAudio(MediaExtractor extractor,
                                   MediaFormat format, Progress progress)
            throws IOException {
        Track track = new Track();
        track.format = format;
        ByteBuffer buffer = ByteBuffer.allocate(256 * 1024);
        while (true) {
            buffer.clear();
            int size = extractor.readSampleData(buffer, 0);
            if (size < 0) break;
            long pts = extractor.getSampleTime();
            if (pts > MAX_DURATION_US) break;
            byte[] data = new byte[size];
            buffer.position(0);
            buffer.limit(size);
            buffer.get(data);
            track.samples.add(new Sample(data, Math.max(0, pts),
                    extractor.getSampleFlags()));
            track.durationUs = Math.max(track.durationUs, pts);
            if (!extractor.advance()) break;
            if (progress != null && track.samples.size() % 200 == 0
                    && !progress.onProgress(30, "Menyiapkan audio")) {
                throw new IOException("Dibatalkan");
            }
        }
        // Durasi track dari format bila ada (lebih akurat dari pts akhir).
        if (format.containsKey(MediaFormat.KEY_DURATION)) {
            long declared = format.getLong(MediaFormat.KEY_DURATION);
            if (declared > 0) track.durationUs = declared;
        }
        return track;
    }

    /** Decode audio non-AAC (mis. MP3) lalu encode ulang ke AAC. */
    private static Track transcodeAudio(MediaExtractor extractor,
                                        MediaFormat inputFormat,
                                        Progress progress) throws IOException {
        int sampleRate = inputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE);
        int channels = inputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
        MediaCodec decoder = MediaCodec.createDecoderByType(
                inputFormat.getString(MediaFormat.KEY_MIME));
        MediaFormat encodeFormat = MediaFormat.createAudioFormat(
                MediaFormat.MIMETYPE_AUDIO_AAC, sampleRate, channels);
        encodeFormat.setInteger(MediaFormat.KEY_BIT_RATE, 128_000);
        encodeFormat.setInteger(MediaFormat.KEY_AAC_PROFILE,
                MediaCodecInfo.CodecProfileLevel.AACObjectLC);
        MediaCodec encoder = MediaCodec.createEncoderByType(
                MediaFormat.MIMETYPE_AUDIO_AAC);
        Track track = new Track();
        try {
            decoder.configure(inputFormat, null, null, 0);
            encoder.configure(encodeFormat, null, null,
                    MediaCodec.CONFIGURE_FLAG_ENCODE);
            decoder.start();
            encoder.start();
            boolean extractorDone = false;
            boolean decoderDone = false;
            boolean encoderDone = false;
            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            while (!encoderDone) {
                if (!extractorDone) {
                    int index = decoder.dequeueInputBuffer(10_000);
                    if (index >= 0) {
                        ByteBuffer input = decoder.getInputBuffer(index);
                        input.clear();
                        int size = extractor.readSampleData(input, 0);
                        if (size < 0
                                || extractor.getSampleTime() > MAX_DURATION_US) {
                            decoder.queueInputBuffer(index, 0, 0, 0,
                                    MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                            extractorDone = true;
                        } else {
                            decoder.queueInputBuffer(index, 0, size,
                                    Math.max(0, extractor.getSampleTime()), 0);
                            extractor.advance();
                        }
                    }
                }
                if (!decoderDone) {
                    int index = decoder.dequeueOutputBuffer(info, 10_000);
                    if (index >= 0) {
                        boolean eos = (info.flags
                                & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0;
                        ByteBuffer pcm = decoder.getOutputBuffer(index);
                        feedEncoder(encoder, pcm, info, eos);
                        decoder.releaseOutputBuffer(index, false);
                        decoderDone = eos;
                    }
                }
                int index = encoder.dequeueOutputBuffer(info, 10_000);
                if (index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    track.format = encoder.getOutputFormat();
                } else if (index >= 0) {
                    ByteBuffer output = encoder.getOutputBuffer(index);
                    if (info.size > 0
                            && (info.flags
                                    & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                        byte[] data = new byte[info.size];
                        output.position(info.offset);
                        output.limit(info.offset + info.size);
                        output.get(data);
                        track.samples.add(new Sample(data,
                                info.presentationTimeUs, info.flags));
                        track.durationUs = Math.max(track.durationUs,
                                info.presentationTimeUs);
                    }
                    encoderDone = (info.flags
                            & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0;
                    encoder.releaseOutputBuffer(index, false);
                }
                if (progress != null && track.samples.size() % 200 == 0
                        && !progress.onProgress(30, "Menyiapkan audio")) {
                    throw new IOException("Dibatalkan");
                }
            }
        } finally {
            try { decoder.stop(); } catch (Exception ignored) { }
            decoder.release();
            try { encoder.stop(); } catch (Exception ignored) { }
            encoder.release();
        }
        if (track.format == null) {
            throw new IOException("Encoder audio tidak menghasilkan format");
        }
        return track;
    }

    private static void feedEncoder(MediaCodec encoder, ByteBuffer pcm,
                                    MediaCodec.BufferInfo info, boolean eos)
            throws IOException {
        int offset = info.offset;
        int remaining = info.size;
        while (remaining > 0 || eos) {
            int index = encoder.dequeueInputBuffer(10_000);
            if (index < 0) continue;
            ByteBuffer input = encoder.getInputBuffer(index);
            input.clear();
            int chunk = Math.min(remaining, input.capacity());
            if (chunk > 0) {
                ByteBuffer slice = pcm.duplicate();
                slice.position(offset);
                slice.limit(offset + chunk);
                input.put(slice);
                offset += chunk;
                remaining -= chunk;
            }
            boolean last = eos && remaining == 0;
            encoder.queueInputBuffer(index, 0, chunk,
                    info.presentationTimeUs,
                    last ? MediaCodec.BUFFER_FLAG_END_OF_STREAM : 0);
            if (remaining == 0) break;
        }
    }

    // ------------------------------------------------------------ mux

    private static void writeMp4(File outFile, Track video, Track audio,
                                 Progress progress) throws IOException {
        MediaMuxer muxer = new MediaMuxer(outFile.getAbsolutePath(),
                MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
        try {
            int videoTrack = muxer.addTrack(video.format);
            int audioTrack = muxer.addTrack(audio.format);
            muxer.start();
            int vi = 0;
            int ai = 0;
            int total = video.samples.size() + audio.samples.size();
            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            while (vi < video.samples.size() || ai < audio.samples.size()) {
                boolean takeVideo = ai >= audio.samples.size()
                        || (vi < video.samples.size()
                                && video.samples.get(vi).ptsUs
                                        <= audio.samples.get(ai).ptsUs);
                Sample sample = takeVideo
                        ? video.samples.get(vi++) : audio.samples.get(ai++);
                info.offset = 0;
                info.size = sample.data.length;
                info.presentationTimeUs = sample.ptsUs;
                info.flags = sample.flags
                        & MediaCodec.BUFFER_FLAG_KEY_FRAME;
                muxer.writeSampleData(takeVideo ? videoTrack : audioTrack,
                        ByteBuffer.wrap(sample.data), info);
                int done = vi + ai;
                if (progress != null && done % 100 == 0
                        && !progress.onProgress(
                                80 + done * 20 / Math.max(1, total),
                                "Menyimpan MP4 foto + audio")) {
                    throw new IOException("Dibatalkan");
                }
            }
            muxer.stop();
        } finally {
            muxer.release();
        }
    }
}
