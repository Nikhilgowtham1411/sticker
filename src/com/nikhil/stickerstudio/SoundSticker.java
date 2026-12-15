package com.nikhil.stickerstudio;

import android.media.MediaCodec;
import android.media.MediaFormat;
import android.media.MediaMuxer;
import java.io.*;
import java.nio.ByteBuffer;
import java.security.MessageDigest;
import org.json.JSONArray;
import org.json.JSONObject;

/** The two files of a WhatsApp sound sticker: Ogg/Opus audio and a WebP that names the audio's hash. */
final class SoundSticker {

    /** Writes 48 kHz mono Ogg/Opus and returns its length in whole seconds. */
    static int ogg(File source, long startMs, long lengthMs, File out) throws Exception {
        if (lengthMs <= 0 || lengthMs > 10000) throw new IOException("Sound duration must be 1 to 10 seconds");
        Mp4Maker.Pcm pcm = Mp4Maker.decode(source, startMs, lengthMs);
        if (pcm == null) throw new IOException("Aa file lo sound ledu");
        final byte[] mono = fitDuration(mono48k(pcm), lengthMs);

        MediaFormat f = MediaFormat.createAudioFormat("audio/opus", 48000, 1);
        f.setInteger(MediaFormat.KEY_BIT_RATE, 32000);
        Mp4Maker.Track track = Mp4Maker.encode("audio/opus", f, new Mp4Maker.Feeder() {
            int off = 0;

            public boolean feed(MediaCodec codec, int index) {
                long pts = off / 2 * 1000000L / 48000;
                if (off >= mono.length) {
                    codec.queueInputBuffer(index, 0, 0, pts, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                    return false;
                }
                ByteBuffer b = codec.getInputBuffer(index);
                b.clear();
                int n = Math.min(Math.min(b.remaining(), 1920), mono.length - off);
                b.put(mono, off, n);
                codec.queueInputBuffer(index, 0, n, pts, 0);
                off += n;
                return true;
            }
        });
        MediaMuxer mux = new MediaMuxer(out.getPath(), 4 /* OGG */);
        int index = mux.addTrack(track.format);
        mux.start();
        Mp4Maker.write(mux, index, track);
        mux.stop();
        mux.release();
        return (int) (mono.length / 2 * 1000L / 48000L);
    }

    
    /** Trim or pad to the exact WebP animation duration so audio and animation end together. */
    private static byte[] fitDuration(byte[] input, long durationMs) {
        int requestedSamples = (int) (durationMs * 48L); // 48 kHz = 48 samples per millisecond
        int samples = ((requestedSamples + 119) / 120) * 120; // Opus supports 2.5 ms frame increments
        byte[] exact = new byte[samples * 2];
        System.arraycopy(input, 0, exact, 0, Math.min(input.length, exact.length));
        return exact;
    }

    private static byte[] mono48k(Mp4Maker.Pcm p) {
        int frames = p.data.length / 2 / p.channels;
        float[] in = new float[frames];
        for (int i = 0; i < frames; i++) {
            int sum = 0;
            for (int c = 0; c < p.channels; c++) {
                int at = (i * p.channels + c) * 2;
                sum += (short) ((p.data[at] & 255) | (p.data[at + 1] << 8));
            }
            in[i] = sum / (float) p.channels;
        }
        int n = (int) (frames * 48000L / p.rate);
        byte[] out = new byte[n * 2];
        for (int i = 0; i < n; i++) {
            double pos = i * (double) p.rate / 48000;
            int a = Math.min(frames - 1, (int) pos), b = Math.min(frames - 1, a + 1);
            int v = Math.round(in[a] + (in[b] - in[a]) * (float) (pos - a));
            out[i * 2] = (byte) v;
            out[i * 2 + 1] = (byte) (v >> 8);
        }
        return out;
    }

    /** Adds WhatsApp's EXIF block (tag 0x5741) to an animated WebP that already has a VP8X header. */
    static byte[] tag(byte[] webp, byte[] audio) throws Exception {
        JSONObject meta = new JSONObject();
        meta.put("sticker-pack-id", java.util.UUID.randomUUID().toString());
        meta.put("sticker-pack-name", "Sticker Studio");
        meta.put("sticker-pack-publisher", "Nikhil");
        meta.put("emojis", new JSONArray().put("🔊"));
        meta.put("sound-sha256", android.util.Base64.encodeToString(
                MessageDigest.getInstance("SHA-256").digest(audio), android.util.Base64.NO_WRAP));
        return addExif(webp, meta.toString().replace("\\/", "/").getBytes("UTF-8"));
    }

    static byte[] addExif(byte[] webp, byte[] json) {
        ByteBuffer exif = ByteBuffer.allocate(26 + json.length);
        exif.put((byte) 'M').put((byte) 'M').putShort((short) 42).putInt(8).putShort((short) 1);
        exif.putShort((short) 0x5741).putShort((short) 7).putInt(json.length).putInt(26).putInt(0).put(json);
        int pad = exif.capacity() & 1;
        ByteBuffer out = ByteBuffer.allocate(webp.length + 8 + exif.capacity() + pad)
                .order(java.nio.ByteOrder.LITTLE_ENDIAN);
        out.put(webp);
        out.put(new byte[]{'E', 'X', 'I', 'F'}).putInt(exif.capacity()).put(exif.array());
        out.putInt(4, out.capacity() - 8);
        out.put(20, (byte) (out.get(20) | 0x08)); // VP8X: has EXIF
        return out.array();
    }
}
