package com.nikhil.stickerstudio;

import android.content.Context;
import android.graphics.*;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import java.util.List;

/** Live sticker preview. Drag on it to move the text. */
final class PreviewView extends View {
    private final Style style;
    private final CropView cropView;
    /** Already cropped frames to play, at 8 fps; null shows the current still frame. */
    List<Bitmap> clip;
    private long clipStartedAt = SystemClock.uptimeMillis();

    void startClipNow() {
        clipStartedAt = SystemClock.uptimeMillis();
        invalidate();
    }

    PreviewView(Context c, Style style, CropView cropView) {
        super(c);
        this.style = style;
        this.cropView = cropView;
    }

    private final Paint checks = checks();

    private static Paint checks() {
        Bitmap b = Bitmap.createBitmap(48, 48, Bitmap.Config.RGB_565);
        Canvas c = new Canvas(b);
        c.drawColor(0xFF1B252C);
        Paint p = new Paint();
        p.setColor(0xFF222E36);
        c.drawRect(0, 0, 24, 24, p);
        c.drawRect(24, 24, 48, 48, p);
        Paint out = new Paint();
        out.setShader(new BitmapShader(b, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT));
        return out;
    }

    @Override
    protected void onDraw(Canvas c) {
        int size = Math.min(getWidth(), getHeight());
        c.save();
        c.translate((getWidth() - size) / 2f, (getHeight() - size) / 2f);
        c.drawRect(0, 0, size, size, checks);
        Bitmap f = cropView.frame;
        float sec = (SystemClock.uptimeMillis() - clipStartedAt) / 1000f;
        if (f != null) {
            if (clip != null && !clip.isEmpty()) {
                style.draw(c, size, clip.get((int) (sec * 8) % clip.size()), null, sec);
            } else {
                RectF r = cropView.crop;
                Rect from = new Rect(Math.round(r.left * f.getWidth()), Math.round(r.top * f.getHeight()),
                        Math.round(r.right * f.getWidth()), Math.round(r.bottom * f.getHeight()));
                if (from.width() > 0 && from.height() > 0) style.draw(c, size, f, from, sec);
            }
        }
        c.restore();
        boolean moving = clip != null || (style.anim != 0 && style.text.length() > 0);
        postInvalidateDelayed(moving ? 40 : 250);
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        int size = Math.min(getWidth(), getHeight());
        if (size == 0) return false;
        style.textX = Math.max(0, Math.min(1, (e.getX() - (getWidth() - size) / 2f) / size));
        style.textY = Math.max(0, Math.min(1, (e.getY() - (getHeight() - size) / 2f) / size));
        invalidate();
        return true;
    }
}
