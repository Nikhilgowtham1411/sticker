package com.nikhil.stickerstudio;

import java.io.ByteArrayOutputStream;
import java.util.List;

/** Builds an animated WebP from single-image WebP files (all with the same canvas size). */
final class WebpAnim {
    static byte[] mux(List<byte[]> frames, int w, int h, int frameMs) {
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        ascii(body, "WEBP");
        ascii(body, "VP8X");
        le(body, 10, 4);
        le(body, 0x12, 4);               // animation + alpha
        le(body, w - 1, 3);
        le(body, h - 1, 3);
        ascii(body, "ANIM");
        le(body, 6, 4);
        le(body, 0, 4);                  // transparent background
        le(body, 0, 2);                  // loop forever
        for (byte[] f : frames) {
            ByteArrayOutputStream a = new ByteArrayOutputStream();
            le(a, 0, 3);
            le(a, 0, 3);
            le(a, w - 1, 3);
            le(a, h - 1, 3);
            le(a, frameMs, 3);
            a.write(0x02);               // do not blend over the previous frame
            copyImageChunks(f, a);
            chunk(body, "ANMF", a.toByteArray());
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ascii(out, "RIFF");
        le(out, body.size(), 4);
        byte[] b = body.toByteArray();
        out.write(b, 0, b.length);
        return out.toByteArray();
    }


    /** Total animated WebP duration from all ANMF frame durations, in milliseconds. */
    static long durationMs(byte[] webp) {
        if (webp == null || webp.length < 12) return 0;
        int p = 12;
        long total = 0;
        while (p + 8 <= webp.length) {
            String id = new String(new char[]{(char) webp[p], (char) webp[p + 1], (char) webp[p + 2], (char) webp[p + 3]});
            int len = (webp[p + 4] & 255) | ((webp[p + 5] & 255) << 8)
                    | ((webp[p + 6] & 255) << 16) | ((webp[p + 7] & 255) << 24);
            int data = p + 8;
            if (len < 0 || data + (long) len > webp.length) return 0;
            if ("ANMF".equals(id) && len >= 16) {
                total += (webp[data + 12] & 255) | ((webp[data + 13] & 255) << 8)
                        | ((webp[data + 14] & 255) << 16);
            }
            p = data + len + (len & 1);
        }
        return total;
    }

    private static void copyImageChunks(byte[] f, ByteArrayOutputStream out) {
        int p = 12;
        while (p + 8 <= f.length) {
            String id = new String(new char[]{(char) f[p], (char) f[p + 1], (char) f[p + 2], (char) f[p + 3]});
            int len = (f[p + 4] & 255) | (f[p + 5] & 255) << 8 | (f[p + 6] & 255) << 16 | (f[p + 7] & 255) << 24;
            int total = 8 + len + (len & 1);
            if (id.equals("ALPH") || id.equals("VP8 ") || id.equals("VP8L")) {
                out.write(f, p, Math.min(total, f.length - p));
                if (total > f.length - p) out.write(0);
            }
            p += total;
        }
    }

    private static void chunk(ByteArrayOutputStream o, String id, byte[] data) {
        ascii(o, id);
        le(o, data.length, 4);
        o.write(data, 0, data.length);
        if ((data.length & 1) == 1) o.write(0);
    }

    private static void ascii(ByteArrayOutputStream o, String s) {
        for (int i = 0; i < s.length(); i++) o.write(s.charAt(i));
    }

    private static void le(ByteArrayOutputStream o, int v, int bytes) {
        for (int i = 0; i < bytes; i++) o.write((v >>> (8 * i)) & 255);
    }
}
