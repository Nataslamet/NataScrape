package com.nata.scraper;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.BitmapFactory;
import android.graphics.Rect;
import android.media.Image;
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
 * Video: H.264 dari bitmap yang sama, 2 fps (gambarnya diam, fps
 * tinggi cuma membebani encoder), sisi panjang maks 1280, dimensi
 * genap, profil/level diserahkan ke encoder perangkat. Audio:
 * track AAC disalin apa adanya bila sumbernya AAC; format lain
 * (mis. MP3) di-transcode ke AAC supaya MP4-nya bisa dibuka
 * WhatsApp/Galeri. Durasi mengikuti audio, dibatasi 90 detik.
 * Hasilnya jujur dilabeli pemanggil sebagai foto + audio, bukan
 * foto live gerak.
 *
 * v1.1.6: perbaikan stall di HP (stuck 30%). Progres sekarang
 * monoton per tahap (audio 36-40, encode 40-85, simpan 85-98),
 * frame diisi bulk per baris (sebelumnya byte-per-byte), output
 * encoder dikuras habis tiap putaran, dan ada watchdog: kalau
 * 20 detik tidak ada kemajuan, proses gagal dengan pesan jelas
 * alih-alih menggantung selamanya. Batal dicek berkala di semua
 * loop.
 */
public final class PhotoAudioMuxer {

    public interface Progress {
        /** @return false untuk membatalkan. */
        boolean onProgress(int percent, String stage);
    }

    private static final int FPS = 2;
    private static final long MAX_DURATION_US = 90_000_000L;
    private static final int MAX_LONG_SIDE = 1280;
    private static final long STALL_TIMEOUT_MS = 20_000L;
    private static final long PROGRESS_INTERVAL_MS = 400L;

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

    /** Watchdog + pelaporan progres berkala untuk loop codec. */
    private static final class Guard {
        private final Progress progress;
        private long lastAdvanceMs = System.currentTimeMillis();
        private long lastReportMs = 0;

        Guard(Progress progress) {
            this.progress = progress;
        }

        void advance() {
            lastAdvanceMs = System.currentTimeMillis();
        }

        /**
         * Lapor progres bila sudah waktunya; lempar IOException bila
         * dibatalkan atau tidak ada kemajuan melewati batas stall.
         */
        void tick(int percent, String stage) throws IOException {
            long now = System.currentTimeMillis();
            if (now - lastAdvanceMs > STALL_TIMEOUT_MS) {
                throw new IOException("Encoder berhenti merespons saat "
                        + stage.toLowerCase()
                        + " (20 detik tanpa kemajuan). Coba lagi ya.");
            }
            if (progress != null && now - lastReportMs >= PROGRESS_INTERVAL_MS) {
                lastReportMs = now;
                if (!progress.onProgress(percent, stage)) {
                    throw new IOException("Dibatalkan");
                }
            }
        }

        void report(int percent, String stage) throws IOException {
            lastReportMs = System.currentTimeMillis();
            if (progress != null && !progress.onProgress(percent, stage)) {
                throw new IOException("Dibatalkan");
            }
        }
    }

    public static void mux(File imageFile, File audioFile, File outFile,
                           Progress progress) throws IOException {
        Guard guard = new Guard(progress);
        guard.report(36, "Menyiapkan audio");
        Bitmap bitmap = decodeScaled(imageFile);
        try {
            Track audio = readAudio(audioFile, guard);
            if (audio.samples.isEmpty()) {
                throw new IOException("Audio tidak terbaca untuk digabung");
            }
            long durationUs = Math.min(
                    audio.durationUs > 0 ? audio.durationUs : 15_000_000L,
                    MAX_DURATION_US);
            guard.report(40, "Membuat MP4 foto + audio");
            Track video = encodeVideo(bitmap, durationUs, guard);
            guard.report(85, "Menyimpan MP4 foto + audio");
            writeMp4(outFile, video, audio, guard);
            guard.report(98, "Menyimpan MP4 foto + audio");
        } finally {
            bitmap.recycle();
        }
    }


    /**
     * Slideshow banyak foto + audio: tiap foto tampil 3 detik
     * (meniru hasil render server seperti Mori), total dibatasi
     * 90 detik, audio dipotong mengikuti slideshow. Ini komposit
     * buatan di HP, BUKAN video gerak foto live asli — gerak ori
     * tidak tersedia dari jalur publik mana pun yang terbukti
     * (TikWM/FreeAPI/TikTokio hanya foto+audio; halaman web kosong;
     * API mobile balas kosong tanpa signature aplikasi).
     */
    public static void muxSlideshow(java.util.List<File> imageFiles,
                                    File audioFile, File outFile,
                                    Progress progress) throws IOException {
        if (imageFiles.size() <= 1) {
            mux(imageFiles.get(0), audioFile, outFile, progress);
            return;
        }
        Guard guard = new Guard(progress);
        guard.report(36, "Menyiapkan audio");
        java.util.List<Bitmap> bitmaps = new java.util.ArrayList<>();
        try {
            Bitmap first = decodeScaled(imageFiles.get(0));
            bitmaps.add(first);
            for (int i = 1; i < imageFiles.size(); i++) {
                Bitmap decoded = decodeScaled(imageFiles.get(i));
                bitmaps.add(fitCanvas(decoded, first.getWidth(),
                        first.getHeight()));
                if (decoded != bitmaps.get(bitmaps.size() - 1)) {
                    decoded.recycle();
                }
                guard.tick(36, "Menyiapkan foto " + (i + 1) + "/"
                        + imageFiles.size());
            }
            Track audio = readAudio(audioFile, guard);
            if (audio.samples.isEmpty()) {
                throw new IOException("Audio tidak terbaca untuk digabung");
            }
            long perPhotoUs = 3_000_000L;
            long durationUs = Math.min(perPhotoUs * bitmaps.size(),
                    MAX_DURATION_US);
            guard.report(40, "Membuat MP4 slideshow foto + audio");
            Track video = encodeVideo(bitmaps, durationUs, perPhotoUs,
                    guard);
            guard.report(85, "Menyimpan MP4 slideshow foto + audio");
            writeMp4(outFile, video, audio, guard, durationUs);
            guard.report(98, "Menyimpan MP4 slideshow foto + audio");
        } finally {
            for (Bitmap b : bitmaps) b.recycle();
        }
    }

    /** Letterbox bitmap ke kanvas hitam ukuran foto pertama. */
    private static Bitmap fitCanvas(Bitmap source, int width, int height) {
        if (source.getWidth() == width && source.getHeight() == height) {
            return source;
        }
        Bitmap canvas = Bitmap.createBitmap(width, height,
                Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(canvas);
        c.drawColor(Color.BLACK);
        float scale = Math.min((float) width / source.getWidth(),
                (float) height / source.getHeight());
        int w = Math.round(source.getWidth() * scale);
        int h = Math.round(source.getHeight() * scale);
        Bitmap scaled = Bitmap.createScaledBitmap(source, w, h, true);
        c.drawBitmap(scaled, (width - w) / 2f, (height - h) / 2f,
                new Paint(Paint.FILTER_BITMAP_FLAG));
        if (scaled != source) scaled.recycle();
        return canvas;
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

    /** Plane Y, U, V, dan UV interleaved (NV12) dari bitmap, sekali saja. */
    private static final class FramePlanes {
        byte[] y;
        byte[] u;
        byte[] v;
        byte[] uvInterleaved;
        int width;
        int height;
    }

    private static FramePlanes toPlanes(Bitmap bitmap) {
        int width = bitmap.getWidth();
        int height = bitmap.getHeight();
        int[] pixels = new int[width * height];
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height);
        FramePlanes planes = new FramePlanes();
        planes.width = width;
        planes.height = height;
        planes.y = new byte[width * height];
        planes.u = new byte[width * height / 4];
        planes.v = new byte[width * height / 4];
        planes.uvInterleaved = new byte[width * height / 2];
        int yIndex = 0;
        int cIndex = 0;
        for (int j = 0; j < height; j++) {
            for (int i = 0; i < width; i++) {
                int rgb = pixels[j * width + i];
                int r = (rgb >> 16) & 0xff;
                int g = (rgb >> 8) & 0xff;
                int b = rgb & 0xff;
                int y = ((66 * r + 129 * g + 25 * b + 128) >> 8) + 16;
                planes.y[yIndex++] = (byte) clamp(y);
                if (j % 2 == 0 && i % 2 == 0) {
                    int u = ((-38 * r - 74 * g + 112 * b + 128) >> 8) + 128;
                    int v = ((112 * r - 94 * g - 18 * b + 128) >> 8) + 128;
                    planes.u[cIndex] = (byte) clamp(u);
                    planes.v[cIndex] = (byte) clamp(v);
                    planes.uvInterleaved[cIndex * 2] = (byte) clamp(u);
                    planes.uvInterleaved[cIndex * 2 + 1] = (byte) clamp(v);
                    cIndex++;
                }
            }
        }
        return planes;
    }

    private static int clamp(int value) {
        return Math.max(0, Math.min(255, value));
    }

    // ------------------------------------------------------------ video

    private static Track encodeVideo(Bitmap bitmap, long durationUs,
                                     Guard guard) throws IOException {
        java.util.List<Bitmap> single = new java.util.ArrayList<>();
        single.add(bitmap);
        return encodeVideo(single, durationUs, durationUs, guard);
    }

    private static Track encodeVideo(java.util.List<Bitmap> bitmaps,
                                     long durationUs, long perPhotoUs,
                                     Guard guard) throws IOException {
        Bitmap bitmap = bitmaps.get(0);
        int width = bitmap.getWidth();
        int height = bitmap.getHeight();
        java.util.List<FramePlanes> planesList =
                new java.util.ArrayList<>();
        for (Bitmap b : bitmaps) planesList.add(toPlanes(b));
        FramePlanes planes = planesList.get(0);
        int frameBytes = width * height * 3 / 2;
        MediaFormat format = MediaFormat.createVideoFormat(
                MediaFormat.MIMETYPE_VIDEO_AVC, width, height);
        format.setInteger(MediaFormat.KEY_COLOR_FORMAT,
                MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible);
        // Gambar diam: bitrate moderat cukup, profil/level biar
        // encoder perangkat yang memilih (memaksakan baseline+level
        // tertentu bisa membuat sebagian encoder menolak/menggantung).
        int bitRate = (int) Math.max(300_000,
                Math.min(900_000, (long) width * height * FPS / 4));
        format.setInteger(MediaFormat.KEY_BIT_RATE, bitRate);
        format.setInteger(MediaFormat.KEY_FRAME_RATE, FPS);
        format.setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 2);
        format.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, frameBytes);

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
            guard.advance();
            while (!outputDone) {
                // Kuras semua output yang tersedia dulu supaya
                // encoder tidak kehabisan buffer output.
                int outputIndex;
                do {
                    outputIndex = codec.dequeueOutputBuffer(info, 0);
                    if (outputIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        track.format = codec.getOutputFormat();
                        guard.advance();
                    } else if (outputIndex >= 0) {
                        ByteBuffer output = codec.getOutputBuffer(outputIndex);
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
                        outputDone = (info.flags
                                & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0;
                        codec.releaseOutputBuffer(outputIndex, false);
                        guard.advance();
                    }
                } while (outputIndex >= 0 && !outputDone);

                if (!inputDone && !outputDone) {
                    int inputIndex = codec.dequeueInputBuffer(10_000);
                    if (inputIndex >= 0) {
                        if (sent >= totalFrames) {
                            codec.queueInputBuffer(inputIndex, 0, 0,
                                    totalFrames * frameDurationUs,
                                    MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                            inputDone = true;
                        } else {
                            int photoIndex = (int) Math.min(
                                    bitmaps.size() - 1,
                                    sent * frameDurationUs
                                            / Math.max(1, perPhotoUs));
                            fillInput(codec, inputIndex,
                                    planesList.get(photoIndex));
                            codec.queueInputBuffer(inputIndex, 0,
                                    frameBytes, sent * frameDurationUs, 0);
                            sent++;
                        }
                        guard.advance();
                    }
                }
                int percent = 40 + (int) (45L * Math.min(sent, totalFrames)
                        / totalFrames);
                guard.tick(percent, "Membuat MP4 foto + audio (frame "
                        + Math.min(sent, totalFrames) + "/" + totalFrames + ")");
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
     * Isi buffer input encoder dari plane yang sudah disiapkan,
     * bulk per baris menghormati stride + crop Image. Fallback:
     * tulis I420 planar langsung ke ByteBuffer.
     */
    private static void fillInput(MediaCodec codec, int inputIndex,
                                  FramePlanes planes) {
        int width = planes.width;
        int height = planes.height;
        try {
            Image image = codec.getInputImage(inputIndex);
            if (image == null) throw new IllegalStateException("no image");
            Image.Plane[] imagePlanes = image.getPlanes();
            Rect crop = image.getCropRect();
            int cropLeft = crop == null ? 0 : crop.left;
            int cropTop = crop == null ? 0 : crop.top;
            copyPlane(imagePlanes[0], planes.y, width, height,
                    cropLeft, cropTop);
            if (imagePlanes[1].getPixelStride() == 2) {
                // Semiplanar (NV12): U dan V selang-seling di plane 1.
                copyInterleaved(imagePlanes[1], planes.uvInterleaved,
                        width, height / 2, cropLeft, cropTop / 2);
            } else {
                copyPlane(imagePlanes[1], planes.u, width / 2, height / 2,
                        cropLeft / 2, cropTop / 2);
                copyPlane(imagePlanes[2], planes.v, width / 2, height / 2,
                        cropLeft / 2, cropTop / 2);
            }
        } catch (Exception e) {
            ByteBuffer input = codec.getInputBuffer(inputIndex);
            if (input == null) return;
            input.clear();
            input.put(planes.y);
            input.put(planes.u);
            input.put(planes.v);
        }
    }

    private static void copyPlane(Image.Plane plane, byte[] source,
                                  int width, int height,
                                  int cropLeft, int cropTop) {
        ByteBuffer buffer = plane.getBuffer();
        int rowStride = plane.getRowStride();
        int pixelStride = plane.getPixelStride();
        if (pixelStride == 1) {
            for (int row = 0; row < height; row++) {
                ByteBuffer slice = buffer.duplicate();
                slice.position((cropTop + row) * rowStride + cropLeft);
                slice.put(source, row * width, width);
            }
        } else {
            for (int row = 0; row < height; row++) {
                int base = (cropTop + row) * rowStride
                        + cropLeft * pixelStride;
                for (int col = 0; col < width; col++) {
                    buffer.put(base + col * pixelStride,
                            source[row * width + col]);
                }
            }
        }
    }

    private static void copyInterleaved(Image.Plane plane, byte[] source,
                                        int rowBytes, int rows,
                                        int cropLeft, int cropTop) {
        ByteBuffer buffer = plane.getBuffer();
        int rowStride = plane.getRowStride();
        for (int row = 0; row < rows; row++) {
            ByteBuffer slice = buffer.duplicate();
            slice.position((cropTop + row) * rowStride + cropLeft);
            slice.put(source, row * rowBytes, rowBytes);
        }
    }

    // ------------------------------------------------------------ audio

    private static Track readAudio(File audioFile, Guard guard)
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
                return copyAudio(extractor, format, guard);
            }
            return transcodeAudio(extractor, format, guard);
        } finally {
            extractor.release();
        }
    }

    private static Track copyAudio(MediaExtractor extractor,
                                   MediaFormat format, Guard guard)
            throws IOException {
        Track track = new Track();
        track.format = format;
        long declared = format.containsKey(MediaFormat.KEY_DURATION)
                ? format.getLong(MediaFormat.KEY_DURATION) : 0;
        ByteBuffer buffer = ByteBuffer.allocate(512 * 1024);
        long lastPts = -1;
        int stuckSamples = 0;
        guard.advance();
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
            if (pts > lastPts) {
                lastPts = pts;
                stuckSamples = 0;
                guard.advance();
            } else if (++stuckSamples > 10_000) {
                throw new IOException(
                        "Track audio berhenti terbaca di tengah jalan");
            }
            if (!extractor.advance()) break;
            int percent = declared > 0
                    ? 36 + (int) (4 * Math.min(pts, declared) / declared)
                    : 38;
            guard.tick(percent, "Menyiapkan audio");
        }
        if (declared > 0) track.durationUs = declared;
        return track;
    }

    /** Decode audio non-AAC (mis. MP3) lalu encode ulang ke AAC. */
    private static Track transcodeAudio(MediaExtractor extractor,
                                        MediaFormat inputFormat,
                                        Guard guard) throws IOException {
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
            guard.advance();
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
                        guard.advance();
                    }
                }
                if (!decoderDone) {
                    int index = decoder.dequeueOutputBuffer(info, 10_000);
                    if (index >= 0) {
                        boolean eos = (info.flags
                                & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0;
                        ByteBuffer pcm = decoder.getOutputBuffer(index);
                        // Salin PCM dulu: feedEncoder bisa menguras
                        // output encoder sambil menunggu input, dan
                        // buffer decoder harus segera dilepas.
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
                        encoderDone = feedEncoder(encoder, pcmBytes, pts,
                                eos, track, guard) || encoderDone;
                    }
                }
                encoderDone = drainEncoder(encoder, track, guard)
                        || encoderDone;
                guard.tick(38, "Menyiapkan audio");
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

    /** Kuras output encoder audio; @return true bila EOS tercapai. */
    private static boolean drainEncoder(MediaCodec encoder, Track track,
                                        Guard guard) {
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
                    track.durationUs = Math.max(track.durationUs,
                            info.presentationTimeUs);
                }
                done = (info.flags
                        & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0;
                encoder.releaseOutputBuffer(index, false);
                guard.advance();
            }
        } while (index >= 0 && !done);
        return done;
    }

    /**
     * Masukkan PCM ke encoder; sambil menunggu buffer input, output
     * encoder tetap dikuras supaya tidak deadlock (penyebab klasik
     * transcode menggantung). @return true bila encoder EOS.
     */
    private static boolean feedEncoder(MediaCodec encoder, byte[] pcm,
                                       long ptsUs, boolean eos,
                                       Track track, Guard guard)
            throws IOException {
        int offset = 0;
        boolean encoderDone = false;
        while (offset < pcm.length || eos) {
            int index = encoder.dequeueInputBuffer(10_000);
            if (index < 0) {
                encoderDone = drainEncoder(encoder, track, guard)
                        || encoderDone;
                guard.tick(38, "Menyiapkan audio");
                continue;
            }
            ByteBuffer input = encoder.getInputBuffer(index);
            input.clear();
            int chunk = Math.min(pcm.length - offset, input.capacity());
            if (chunk > 0) {
                input.put(pcm, offset, chunk);
                offset += chunk;
            }
            boolean last = eos && offset >= pcm.length;
            encoder.queueInputBuffer(index, 0, chunk, ptsUs,
                    last ? MediaCodec.BUFFER_FLAG_END_OF_STREAM : 0);
            guard.advance();
            if (offset >= pcm.length) break;
        }
        return encoderDone;
    }

    // ------------------------------------------------------------ mux

    private static void writeMp4(File outFile, Track video, Track audio,
                                 Guard guard) throws IOException {
        writeMp4(outFile, video, audio, guard, Long.MAX_VALUE);
    }

    private static void writeMp4(File outFile, Track video, Track audio,
                                 Guard guard, long maxPtsUs)
            throws IOException {
        MediaMuxer muxer = new MediaMuxer(outFile.getAbsolutePath(),
                MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
        boolean stopped = false;
        try {
            int videoTrack = muxer.addTrack(video.format);
            int audioTrack = muxer.addTrack(audio.format);
            muxer.start();
            int vi = 0;
            int ai = 0;
            int total = Math.max(1, video.samples.size() + audio.samples.size());
            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            guard.advance();
            while (vi < video.samples.size() || ai < audio.samples.size()) {
                boolean takeVideo = ai >= audio.samples.size()
                        || (vi < video.samples.size()
                                && video.samples.get(vi).ptsUs
                                        <= audio.samples.get(ai).ptsUs);
                Sample sample = takeVideo
                        ? video.samples.get(vi++) : audio.samples.get(ai++);
                if (!takeVideo && sample.ptsUs > maxPtsUs) continue;
                info.offset = 0;
                info.size = sample.data.length;
                info.presentationTimeUs = sample.ptsUs;
                info.flags = sample.flags
                        & MediaCodec.BUFFER_FLAG_KEY_FRAME;
                muxer.writeSampleData(takeVideo ? videoTrack : audioTrack,
                        ByteBuffer.wrap(sample.data), info);
                int done = vi + ai;
                if (done % 50 == 0) {
                    guard.advance();
                    guard.tick(85 + done * 13 / total,
                            "Menyimpan MP4 foto + audio");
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
