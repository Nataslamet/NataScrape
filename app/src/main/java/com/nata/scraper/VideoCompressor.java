package com.nata.scraper;

import android.content.Context;
import android.graphics.Rect;
import android.media.Image;
import android.media.MediaCodec;
import android.media.MediaCodecInfo;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaMuxer;
import android.net.Uri;

import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;

/**
 * Kompres video hasil unduhan di HP (v1.5.0): transcode H.264 ke
 * sisi pendek maks 720/480, audio AAC disalin (non-AAC
 * di-transcode ke AAC), hasil file terpisah — file asli tidak
 * disentuh. Watchdog 20 detik + batal seperti encoder
 * PhotoAudioMuxer. Sampel hasil ditampung di memori sebelum mux,
 * jadi video sangat panjang bisa berat; label UI jujur soal itu.
 */
public final class VideoCompressor {

    public interface Progress {
        boolean onProgress(int percent, String stage);
    }

    private static final long STALL_MS = 20_000L;

    private VideoCompressor() {
    }

    private static final class Sample {
        final byte[] data; final long ptsUs; final int flags;
        Sample(byte[] d, long p, int f) { data = d; ptsUs = p; flags = f; }
    }

    private static final class Track {
        MediaFormat format;
        final List<Sample> samples = new ArrayList<>();
    }

    private static final class Guard {
        private final Progress progress;
        private long lastAdvance = System.currentTimeMillis();
        private long lastReport = 0;
        Guard(Progress p) { progress = p; }
        void advance() { lastAdvance = System.currentTimeMillis(); }
        void tick(int percent, String stage) throws IOException {
            long now = System.currentTimeMillis();
            if (now - lastAdvance > STALL_MS) {
                throw new IOException("Encoder kompres berhenti merespons saat "
                        + stage.toLowerCase() + " (20 detik tanpa kemajuan).");
            }
            if (progress != null && now - lastReport >= 400) {
                lastReport = now;
                if (!progress.onProgress(percent, stage)) {
                    throw new IOException("Dibatalkan");
                }
            }
        }
        void report(int percent, String stage) throws IOException {
            lastReport = System.currentTimeMillis();
            if (progress != null && !progress.onProgress(percent, stage)) {
                throw new IOException("Dibatalkan");
            }
        }
    }

    /** Dimensi target: sisi pendek <= target, aspek sama, genap, tanpa upscale. */
    static int[] targetSize(int width, int height, int targetShortSide) {
        int shortSide = Math.min(width, height);
        if (shortSide <= targetShortSide) {
            return new int[]{Math.max(16, width & ~1), Math.max(16, height & ~1)};
        }
        float scale = (float) targetShortSide / shortSide;
        return new int[]{
                Math.max(16, Math.round(width * scale) & ~1),
                Math.max(16, Math.round(height * scale) & ~1)};
    }

    public static void compress(Context context, Uri source, File outFile,
                                int targetShortSide, Progress progress)
            throws IOException {
        Guard guard = new Guard(progress);
        guard.report(2, "Menyiapkan kompres " + targetShortSide + "p");
        Track video = transcodeVideo(context, source, targetShortSide, guard);
        guard.report(90, "Menyiapkan audio hasil kompres");
        Track audio = readAudio(context, source, guard);
        guard.report(94, "Menyimpan video hasil kompres");
        writeMp4(outFile, video, audio, guard);
        guard.report(99, "Menyimpan video hasil kompres");
    }

    private static Track transcodeVideo(Context context, Uri source,
                                        int targetShortSide, Guard guard)
            throws IOException {
        MediaExtractor extractor = new MediaExtractor();
        MediaCodec decoder = null;
        MediaCodec encoder = null;
        try {
            extractor.setDataSource(context, source, null);
            int trackIndex = -1;
            MediaFormat inputFormat = null;
            for (int i = 0; i < extractor.getTrackCount(); i++) {
                MediaFormat f = extractor.getTrackFormat(i);
                String mime = f.getString(MediaFormat.KEY_MIME);
                if (mime != null && mime.startsWith("video/")) {
                    trackIndex = i; inputFormat = f; break;
                }
            }
            if (trackIndex < 0) throw new IOException("File ini tidak punya track video");
            extractor.selectTrack(trackIndex);
            int width = inputFormat.getInteger(MediaFormat.KEY_WIDTH);
            int height = inputFormat.getInteger(MediaFormat.KEY_HEIGHT);
            long durationUs = inputFormat.containsKey(MediaFormat.KEY_DURATION)
                    ? inputFormat.getLong(MediaFormat.KEY_DURATION) : 0;
            int[] size = targetSize(width, height, targetShortSide);
            int outW = size[0], outH = size[1];

            decoder = MediaCodec.createDecoderByType(
                    inputFormat.getString(MediaFormat.KEY_MIME));
            // Minta output YUV420 fleksibel supaya bisa diskala manual.
            inputFormat.setInteger(MediaFormat.KEY_COLOR_FORMAT,
                    MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible);
            decoder.configure(inputFormat, null, null, 0);

            MediaFormat encodeFormat = MediaFormat.createVideoFormat(
                    MediaFormat.MIMETYPE_VIDEO_AVC, outW, outH);
            encodeFormat.setInteger(MediaFormat.KEY_COLOR_FORMAT,
                    MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible);
            int bitRate = (int) Math.max(400_000,
                    Math.min(4_000_000, (long) outW * outH * 30 / 10));
            encodeFormat.setInteger(MediaFormat.KEY_BIT_RATE, bitRate);
            encodeFormat.setInteger(MediaFormat.KEY_FRAME_RATE, 30);
            encodeFormat.setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 2);
            encodeFormat.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE,
                    outW * outH * 3 / 2);
            encoder = MediaCodec.createEncoderByType(
                    MediaFormat.MIMETYPE_VIDEO_AVC);
            encoder.configure(encodeFormat, null, null,
                    MediaCodec.CONFIGURE_FLAG_ENCODE);
            decoder.start();
            encoder.start();

            Track track = new Track();
            boolean extractorDone = false;
            boolean decoderDone = false;
            boolean encoderDone = false;
            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            guard.advance();
            while (!encoderDone) {
                if (!extractorDone) {
                    int index = decoder.dequeueInputBuffer(10_000);
                    if (index >= 0) {
                        ByteBuffer input = decoder.getInputBuffer(index);
                        input.clear();
                        int sampleSize = extractor.readSampleData(input, 0);
                        if (sampleSize < 0) {
                            decoder.queueInputBuffer(index, 0, 0, 0,
                                    MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                            extractorDone = true;
                        } else {
                            decoder.queueInputBuffer(index, 0, sampleSize,
                                    Math.max(0, extractor.getSampleTime()), 0);
                            extractor.advance();
                        }
                        guard.advance();
                    }
                }
                if (!decoderDone) {
                    int index = decoder.dequeueOutputBuffer(info, 10_000);
                    if (index >= 0) {
                        boolean eos = (info.flags
                                & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0;
                        long pts = info.presentationTimeUs;
                        byte[][] planes = null;
                        int srcW = width, srcH = height;
                        if (info.size > 0) {
                            Image image = decoder.getOutputImage(index);
                            if (image != null) {
                                srcW = image.getWidth();
                                srcH = image.getHeight();
                                planes = extractPlanes(image);
                            }
                        }
                        decoder.releaseOutputBuffer(index, false);
                        decoderDone = eos;
                        guard.advance();
                        if (planes != null) {
                            feedFrame(encoder, planes, srcW, srcH,
                                    outW, outH, pts, false, track, guard);
                        }
                        if (eos) {
                            feedFrame(encoder, null, srcW, srcH,
                                    outW, outH, pts, true, track, guard);
                        }
                        int percent = durationUs > 0
                                ? 5 + (int) (82 * Math.min(pts, durationUs)
                                        / durationUs)
                                : 40;
                        guard.tick(Math.min(87, percent),
                                "Mengompres video ke " + targetShortSide + "p");
                    }
                }
                encoderDone = drain(encoder, track, guard) || encoderDone;
                guard.tick(50, "Mengompres video ke " + targetShortSide + "p");
            }
            if (track.format == null || track.samples.isEmpty()) {
                throw new IOException("Kompres tidak menghasilkan frame video");
            }
            return track;
        } finally {
            extractor.release();
            if (decoder != null) {
                try { decoder.stop(); } catch (Exception ignored) { }
                decoder.release();
            }
            if (encoder != null) {
                try { encoder.stop(); } catch (Exception ignored) { }
                encoder.release();
            }
        }
    }

    /** Ambil plane Y/U/V (I420) dari Image decoder, hormati stride/crop. */
    private static byte[][] extractPlanes(Image image) {
        Rect crop = image.getCropRect();
        int left = crop == null ? 0 : crop.left;
        int top = crop == null ? 0 : crop.top;
        int w = image.getWidth(), h = image.getHeight();
        Image.Plane[] planes = image.getPlanes();
        byte[] y = copyPlane(planes[0], w, h, left, top);
        byte[] u = copyPlane(planes[1], w / 2, h / 2, left / 2, top / 2);
        byte[] v = copyPlane(planes[2], w / 2, h / 2, left / 2, top / 2);
        return new byte[][]{y, u, v};
    }

    private static byte[] copyPlane(Image.Plane plane, int w, int h,
                                    int left, int top) {
        byte[] out = new byte[w * h];
        ByteBuffer buffer = plane.getBuffer();
        int rowStride = plane.getRowStride();
        int pixelStride = plane.getPixelStride();
        if (pixelStride == 1) {
            for (int row = 0; row < h; row++) {
                ByteBuffer slice = buffer.duplicate();
                slice.position((top + row) * rowStride + left);
                slice.get(out, row * w, w);
            }
        } else {
            for (int row = 0; row < h; row++) {
                int base = (top + row) * rowStride + left * pixelStride;
                for (int col = 0; col < w; col++) {
                    out[row * w + col] = buffer.get(base + col * pixelStride);
                }
            }
        }
        return out;
    }

    /** Skala nearest-neighbor satu plane. */
    static byte[] scalePlane(byte[] src, int srcW, int srcH, int dstW, int dstH) {
        if (srcW == dstW && srcH == dstH) return src;
        byte[] out = new byte[dstW * dstH];
        for (int y = 0; y < dstH; y++) {
            int srcY = Math.min(srcH - 1, y * srcH / dstH);
            int srcRow = srcY * srcW;
            int dstRow = y * dstW;
            for (int x = 0; x < dstW; x++) {
                out[dstRow + x] = src[srcRow + Math.min(srcW - 1, x * srcW / dstW)];
            }
        }
        return out;
    }

    private static void feedFrame(MediaCodec encoder, byte[][] planes,
                                  int srcW, int srcH, int outW, int outH,
                                  long ptsUs, boolean eos,
                                  Track track, Guard guard) throws IOException {
        byte[] y = null, u = null, v = null;
        if (planes != null) {
            y = scalePlane(planes[0], srcW, srcH, outW, outH);
            u = scalePlane(planes[1], srcW / 2, srcH / 2, outW / 2, outH / 2);
            v = scalePlane(planes[2], srcW / 2, srcH / 2, outW / 2, outH / 2);
        }
        while (true) {
            int index = encoder.dequeueInputBuffer(10_000);
            if (index < 0) {
                drain(encoder, track, guard);
                guard.tick(50, "Mengompres video");
                continue;
            }
            if (eos) {
                encoder.queueInputBuffer(index, 0, 0, ptsUs,
                        MediaCodec.BUFFER_FLAG_END_OF_STREAM);
            } else {
                fillEncoderImage(encoder, index, y, u, v, outW, outH);
                encoder.queueInputBuffer(index, 0, outW * outH * 3 / 2,
                        ptsUs, 0);
            }
            guard.advance();
            return;
        }
    }

    private static void fillEncoderImage(MediaCodec encoder, int index,
                                         byte[] y, byte[] u, byte[] v,
                                         int w, int h) {
        try {
            Image image = encoder.getInputImage(index);
            if (image == null) throw new IllegalStateException("no image");
            Rect crop = image.getCropRect();
            int left = crop == null ? 0 : crop.left;
            int top = crop == null ? 0 : crop.top;
            Image.Plane[] planes = image.getPlanes();
            putPlane(planes[0], y, w, h, left, top);
            if (planes[1].getPixelStride() == 2) {
                byte[] uv = new byte[w * h / 2];
                for (int i = 0; i < w * h / 4; i++) {
                    uv[i * 2] = u[i];
                    uv[i * 2 + 1] = v[i];
                }
                putPlane(planes[1], uv, w, h / 2, left, top / 2);
            } else {
                putPlane(planes[1], u, w / 2, h / 2, left / 2, top / 2);
                putPlane(planes[2], v, w / 2, h / 2, left / 2, top / 2);
            }
        } catch (Exception e) {
            ByteBuffer input = encoder.getInputBuffer(index);
            if (input == null) return;
            input.clear();
            input.put(y); input.put(u); input.put(v);
        }
    }

    private static void putPlane(Image.Plane plane, byte[] src,
                                 int w, int h, int left, int top) {
        ByteBuffer buffer = plane.getBuffer();
        int rowStride = plane.getRowStride();
        int pixelStride = plane.getPixelStride();
        if (pixelStride == 1) {
            for (int row = 0; row < h; row++) {
                ByteBuffer slice = buffer.duplicate();
                slice.position((top + row) * rowStride + left);
                slice.put(src, row * w, w);
            }
        } else {
            for (int row = 0; row < h; row++) {
                int base = (top + row) * rowStride + left * pixelStride;
                for (int col = 0; col < w; col++) {
                    buffer.put(base + col * pixelStride, src[row * w + col]);
                }
            }
        }
    }

    private static boolean drain(MediaCodec encoder, Track track, Guard guard) {
        boolean done = false;
        MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
        int index;
        do {
            index = encoder.dequeueOutputBuffer(info, 0);
            if (index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                track.format = encoder.getOutputFormat();
                guard.advance();
            } else if (index >= 0) {
                ByteBuffer output = encoder.getOutputBuffer(index);
                if (info.size > 0 && output != null
                        && (info.flags
                                & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                    byte[] data = new byte[info.size];
                    output.position(info.offset);
                    output.limit(info.offset + info.size);
                    output.get(data);
                    track.samples.add(new Sample(data,
                            info.presentationTimeUs, info.flags));
                }
                done = (info.flags
                        & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0;
                encoder.releaseOutputBuffer(index, false);
                guard.advance();
            }
        } while (index >= 0 && !done);
        return done;
    }

    /** Audio: salin AAC apa adanya; non-AAC di-transcode ke AAC. */
    private static Track readAudio(Context context, Uri source, Guard guard)
            throws IOException {
        MediaExtractor extractor = new MediaExtractor();
        try {
            extractor.setDataSource(context, source, null);
            int trackIndex = -1;
            MediaFormat format = null;
            for (int i = 0; i < extractor.getTrackCount(); i++) {
                MediaFormat f = extractor.getTrackFormat(i);
                String mime = f.getString(MediaFormat.KEY_MIME);
                if (mime != null && mime.startsWith("audio/")) {
                    trackIndex = i; format = f; break;
                }
            }
            if (trackIndex < 0) return null;
            extractor.selectTrack(trackIndex);
            if (MediaFormat.MIMETYPE_AUDIO_AAC.equals(
                    format.getString(MediaFormat.KEY_MIME))) {
                Track track = new Track();
                track.format = format;
                ByteBuffer buffer = ByteBuffer.allocate(512 * 1024);
                guard.advance();
                while (true) {
                    buffer.clear();
                    int size = extractor.readSampleData(buffer, 0);
                    if (size < 0) break;
                    byte[] data = new byte[size];
                    buffer.position(0); buffer.limit(size); buffer.get(data);
                    track.samples.add(new Sample(data,
                            Math.max(0, extractor.getSampleTime()),
                            extractor.getSampleFlags()));
                    guard.advance();
                    if (!extractor.advance()) break;
                    guard.tick(92, "Menyiapkan audio hasil kompres");
                }
                return track.samples.isEmpty() ? null : track;
            }
            return transcodeAudio(extractor, format, guard);
        } finally {
            extractor.release();
        }
    }

    private static Track transcodeAudio(MediaExtractor extractor,
                                        MediaFormat inputFormat, Guard guard)
            throws IOException {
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
            decoder.start(); encoder.start();
            boolean extractorDone = false, decoderDone = false, encoderDone = false;
            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            guard.advance();
            while (!encoderDone) {
                if (!extractorDone) {
                    int index = decoder.dequeueInputBuffer(10_000);
                    if (index >= 0) {
                        ByteBuffer input = decoder.getInputBuffer(index);
                        input.clear();
                        int size = extractor.readSampleData(input, 0);
                        if (size < 0) {
                            decoder.queueInputBuffer(index, 0, 0, 0,
                                    MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                            extractorDone = true;
                        } else {
                            decoder.queueInputBuffer(index, 0, size,
                                    Math.max(0, extractor.getSampleTime()), 0);
                            extractor.advance();
                        }
                        guard.advance();
                    }
                }
                if (!decoderDone) {
                    int index = decoder.dequeueOutputBuffer(info, 10_000);
                    if (index >= 0) {
                        boolean eos = (info.flags
                                & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0;
                        ByteBuffer pcm = decoder.getOutputBuffer(index);
                        byte[] pcmBytes = new byte[Math.max(0, info.size)];
                        if (pcm != null && info.size > 0) {
                            ByteBuffer slice = pcm.duplicate();
                            slice.position(info.offset);
                            slice.limit(info.offset + info.size);
                            slice.get(pcmBytes);
                        }
                        long pts = info.presentationTimeUs;
                        decoder.releaseOutputBuffer(index, false);
                        decoderDone = eos;
                        guard.advance();
                        encoderDone = feedPcm(encoder, pcmBytes, pts, eos,
                                track, guard) || encoderDone;
                    }
                }
                encoderDone = drain(encoder, track, guard) || encoderDone;
                guard.tick(92, "Menyiapkan audio hasil kompres");
            }
        } finally {
            try { decoder.stop(); } catch (Exception ignored) { }
            decoder.release();
            try { encoder.stop(); } catch (Exception ignored) { }
            encoder.release();
        }
        return track.format == null || track.samples.isEmpty() ? null : track;
    }

    private static boolean feedPcm(MediaCodec encoder, byte[] pcm, long ptsUs,
                                   boolean eos, Track track, Guard guard)
            throws IOException {
        int offset = 0;
        boolean done = false;
        while (offset < pcm.length || eos) {
            int index = encoder.dequeueInputBuffer(10_000);
            if (index < 0) {
                done = drain(encoder, track, guard) || done;
                guard.tick(92, "Menyiapkan audio hasil kompres");
                continue;
            }
            ByteBuffer input = encoder.getInputBuffer(index);
            input.clear();
            int chunk = Math.min(pcm.length - offset, input.capacity());
            if (chunk > 0) { input.put(pcm, offset, chunk); offset += chunk; }
            boolean last = eos && offset >= pcm.length;
            encoder.queueInputBuffer(index, 0, chunk, ptsUs,
                    last ? MediaCodec.BUFFER_FLAG_END_OF_STREAM : 0);
            guard.advance();
            if (offset >= pcm.length) break;
        }
        return done;
    }

    private static void writeMp4(File outFile, Track video, Track audio,
                                 Guard guard) throws IOException {
        MediaMuxer muxer = new MediaMuxer(outFile.getAbsolutePath(),
                MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
        boolean stopped = false;
        try {
            int videoTrack = muxer.addTrack(video.format);
            int audioTrack = audio == null ? -1 : muxer.addTrack(audio.format);
            muxer.start();
            int vi = 0, ai = 0;
            int audioCount = audio == null ? 0 : audio.samples.size();
            int total = Math.max(1, video.samples.size() + audioCount);
            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            guard.advance();
            while (vi < video.samples.size() || ai < audioCount) {
                boolean takeVideo = ai >= audioCount
                        || (vi < video.samples.size()
                                && video.samples.get(vi).ptsUs
                                        <= audio.samples.get(ai).ptsUs);
                Sample sample = takeVideo
                        ? video.samples.get(vi++) : audio.samples.get(ai++);
                info.offset = 0;
                info.size = sample.data.length;
                info.presentationTimeUs = sample.ptsUs;
                info.flags = sample.flags & MediaCodec.BUFFER_FLAG_KEY_FRAME;
                muxer.writeSampleData(takeVideo ? videoTrack : audioTrack,
                        ByteBuffer.wrap(sample.data), info);
                int doneCount = vi + ai;
                if (doneCount % 100 == 0) {
                    guard.advance();
                    guard.tick(94 + doneCount * 5 / total,
                            "Menyimpan video hasil kompres");
                }
            }
            muxer.stop();
            stopped = true;
        } finally {
            muxer.release();
            if (!stopped && outFile.exists()) outFile.delete();
        }
    }
}
