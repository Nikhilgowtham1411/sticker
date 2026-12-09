package com.nikhil.stickerstudio;

import android.graphics.*;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.List;

/** Turns a source + style into a WhatsApp animated sticker (512x512, at most 500 KB). */
final class Maker {
    static final int LIMIT = 500 * 1000;

    static byte[] sticker(Source src, Style st, RectF crop, long startMs, long endMs) throws Exception {
        long length;
        List<Bitmap> raw = new ArrayList<Bitmap>();
        final int baseFps = 12;
        if (src.video) {
            length = Math.max(500, Math.min(10000, endMs - startMs));
            int n = Math.max(2, (int) (length * baseFps / 1000));
            for (int i = 0; i < n; i++) {
                Bitmap b = src.cropped(startMs + i * 1000L / baseFps, crop, 512);
                if (b != null) raw.add(b);
            }
        } else {
            length = st.anim == 0 || st.text.trim().length() == 0 ? 1000 : 2000;
            raw.add(src.cropped(0, crop, 512));
        }
        if (raw.isEmpty()) throw new Exception("Video frames chadavaleka poyanu");

        // {fps, quality, detail%}
        int[][] tries = {{12, 75, 100}, {12, 50, 100}, {10, 40, 100}, {8, 35, 100}, {8, 18, 80},
                {6, 12, 70}, {5, 5, 55}, {4, 1, 40}};
        boolean still = !src.video && (st.anim == 0 || st.text.trim().length() == 0);
        Bitmap canvas = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888);
        for (int[] t : tries) {
            int fps = still ? 2 : t[0];
            int n = Math.max(2, (int) (length * fps / 1000));
            int frameMs = (int) (length / n);
            List<byte[]> frames = new ArrayList<byte[]>();
            int total = 0;
            for (int i = 0; i < n && total <= LIMIT; i++) {
                float sec = i * frameMs / 1000f;
                Bitmap in = raw.get(Math.min(raw.size() - 1, (int) (sec * baseFps)));
                if (t[2] < 100) {
                    in = Bitmap.createScaledBitmap(in, Math.max(1, in.getWidth() * t[2] / 100),
                            Math.max(1, in.getHeight() * t[2] / 100), true);
                }
                canvas.eraseColor(0);
                st.draw(new Canvas(canvas), 512, in, null, sec);
                ByteArrayOutputStream o = new ByteArrayOutputStream();
                canvas.compress(Bitmap.CompressFormat.WEBP, t[1], o);
                frames.add(o.toByteArray());
                total += o.size();
            }
            if (total <= LIMIT) {
                byte[] out = WebpAnim.mux(frames, 512, 512, frameMs);
                if (out.length <= LIMIT) return out;
            }
        }
        throw new Exception("500 KB lo pattaledu. Trim konchem taggiyandi.");
    }
}
