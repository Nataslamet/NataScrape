package com.nata.scraper;

import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaMuxer;

import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;

/**
 * Ekstrak trek audio dari file video jadi M4A tanpa transcode
 * (fitur "Audio saja" IG/FB/X, v1.3.0). Hanya bisa bila codec
 * audionya AAC (audio/mp4a-latm) — format yang dipakai hampir
 * semua video IG/FB/X. Codec lain ditolak dengan pesan jujur,
 * bukan dikonversi diam-diam. Video tanpa trek audio (mis. GIF
 * X) juga ditolak jelas.
 */
public final class AudioExtractor {

    private AudioExtractor() {
    }

    public static void extract(File videoFile, File destM4a)
            throws IOException {
        MediaExtractor extractor = new MediaExtractor();
        MediaMuxer muxer = null;
        try {
            extractor.setDataSource(videoFile.getAbsolutePath());
            int audioTrack = -1;
            MediaFormat audioFormat = null;
            String foundMime = "";
            for (int i = 0; i < extractor.getTrackCount(); i++) {
                MediaFormat format = extractor.getTrackFormat(i);
                String mime = format.getString(MediaFormat.KEY_MIME);
                if (mime != null && mime.startsWith("audio/")) {
                    audioTrack = i;
                    audioFormat = format;
                    foundMime = mime;
                    break;
                }
            }
            if (audioTrack < 0) {
                throw new IOException("Video ini tidak punya trek audio "
                        + "(mungkin GIF), jadi tidak ada audio yang bisa "
                        + "diambil.");
            }
            if (!"audio/mp4a-latm".equals(foundMime)) {
                throw new IOException("Trek audionya bukan AAC ("
                        + foundMime + "), jadi tidak bisa diekstrak jadi "
                        + "M4A tanpa konversi. Unduh videonya saja ya.");
            }
            extractor.selectTrack(audioTrack);
            muxer = new MediaMuxer(destM4a.getAbsolutePath(),
                    MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
            int muxTrack = muxer.addTrack(audioFormat);
            muxer.start();
            ByteBuffer buffer = ByteBuffer.allocate(1024 * 1024);
            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            long samples = 0;
            while (true) {
                int size = extractor.readSampleData(buffer, 0);
                if (size < 0) break;
                info.offset = 0;
                info.size = size;
                info.presentationTimeUs = extractor.getSampleTime();
                info.flags = (extractor.getSampleFlags()
                        & MediaExtractor.SAMPLE_FLAG_SYNC) != 0
                        ? MediaCodec.BUFFER_FLAG_KEY_FRAME : 0;
                muxer.writeSampleData(muxTrack, buffer, info);
                samples++;
                if (!extractor.advance()) break;
            }
            if (samples == 0) {
                throw new IOException("Trek audio kosong, tidak ada yang "
                        + "bisa diekstrak.");
            }
        } finally {
            try {
                if (muxer != null) {
                    muxer.stop();
                    muxer.release();
                }
            } catch (Exception ignored) {
            }
            extractor.release();
        }
    }
}
