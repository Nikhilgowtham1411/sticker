package com.nikhil.stickerstudio;

import android.content.Context;
import android.graphics.*;
import android.media.ExifInterface;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import java.io.*;

/** A picked video or photo, copied into the cache. */
final class Source {
    File file;
    boolean video;
    long durationMs;
    private int videoWidth, videoHeight;
    private MediaMetadataRetriever retriever;
    private Bitmap photo;

    static File copy(Context c, Uri uri, String name) throws IOException {
        File f = new File(c.getCacheDir(), name);
        InputStream in = c.getContentResolver().openInputStream(uri);
        if (in == null) throw new IOException("File open avvaledu");
        OutputStream out = new FileOutputStream(f);
        try {
            byte[] buf = new byte[65536];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        } finally {
            in.close();
            out.close();
        }
        return f;
    }

    static Source open(Context c, Uri uri, String name) throws Exception {
        Source s = new Source();
        String type = c.getContentResolver().getType(uri);
        s.video = type != null && type.startsWith("video");
        s.file = copy(c, uri, name);
        if (s.video) {
            s.retriever = new MediaMetadataRetriever();
            s.retriever.setDataSource(s.file.getPath());
            String d = s.retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
            s.durationMs = d == null ? 0 : Long.parseLong(d);
            String vw = s.retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH);
            String vh = s.retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT);
            String rotation = s.retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION);
            s.videoWidth = vw == null ? 0 : Integer.parseInt(vw);
            s.videoHeight = vh == null ? 0 : Integer.parseInt(vh);
            if (rotation != null && (Integer.parseInt(rotation) == 90 || Integer.parseInt(rotation) == 270)) {
                int swap = s.videoWidth;
                s.videoWidth = s.videoHeight;
                s.videoHeight = swap;
            }
        } else {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(s.file.getPath(), o);
            o.inSampleSize = 1;
            while (Math.max(o.outWidth, o.outHeight) / o.inSampleSize > 2048) o.inSampleSize *= 2;
            o.inJustDecodeBounds = false;
            Bitmap b = BitmapFactory.decodeFile(s.file.getPath(), o);
            if (b == null) throw new IOException("Ee file support avvadu");
            int rot = 0;
            try {
                int e = new ExifInterface(s.file.getPath()).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1);
                rot = e == 6 ? 90 : e == 3 ? 180 : e == 8 ? 270 : 0;
            } catch (IOException ignored) {
            }
            if (rot != 0) {
                Matrix m = new Matrix();
                m.postRotate(rot);
                b = Bitmap.createBitmap(b, 0, 0, b.getWidth(), b.getHeight(), m, true);
            }
            s.photo = b;
        }
        if (s.frame(0) == null) throw new IOException("Frame chadavaleka poyanu");
        return s;
    }

    synchronized Bitmap frame(long ms) {
        if (!video) return photo;
        long safe = Math.max(0, Math.min(ms, durationMs - 40));
        return retriever.getFrameAtTime(safe * 1000, MediaMetadataRetriever.OPTION_CLOSEST);
    }

    /** Small copy of a frame for the on-screen views, so drawing stays smooth. */
    Bitmap screenFrame(long ms) {
        Bitmap b = frame(ms);
        if (b == null) return null;
        float k = 720f / Math.max(b.getWidth(), b.getHeight());
        return k >= 1 ? b : Bitmap.createScaledBitmap(b, Math.max(1, Math.round(b.getWidth() * k)),
                Math.max(1, Math.round(b.getHeight() * k)), true);
    }

    /** Decode a bounded-size video frame before cropping; avoids full-resolution 4K frame allocations. */
    Bitmap cropped(long ms, RectF crop, int maxSide) {
        Bitmap b;
        if (video && videoWidth > 0 && videoHeight > 0) {
            int decodeSide = Math.max(720, Math.min(1024, maxSide * 2));
            float scale = Math.min(1f, decodeSide / (float) Math.max(videoWidth, videoHeight));
            int dw = Math.max(1, Math.round(videoWidth * scale));
            int dh = Math.max(1, Math.round(videoHeight * scale));
            long safe = Math.max(0, Math.min(ms, durationMs - 40));
            synchronized (this) {
                b = retriever.getScaledFrameAtTime(safe * 1000,
                        MediaMetadataRetriever.OPTION_CLOSEST, dw, dh);
            }
            if (b == null) b = frame(ms);
        } else {
            b = frame(ms);
        }
        if (b == null) return null;
        int x = Math.max(0, Math.min(b.getWidth() - 1, Math.round(crop.left * b.getWidth())));
        int y = Math.max(0, Math.min(b.getHeight() - 1, Math.round(crop.top * b.getHeight())));
        int w = Math.max(1, Math.min(b.getWidth() - x, Math.round(crop.width() * b.getWidth())));
        int h = Math.max(1, Math.min(b.getHeight() - y, Math.round(crop.height() * b.getHeight())));
        float k = Math.min(1f, maxSide / (float) Math.max(w, h));
        Matrix m = new Matrix();
        m.postScale(k, k);
        return Bitmap.createBitmap(b, x, y, w, h, m, true);
    }
}
