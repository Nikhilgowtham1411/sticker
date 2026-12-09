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
    private final long born = SystemClock.uptimeMillis();

    PreviewView(Context c, Style style, CropView cropView) {
        super(c);
        this.style = style;
        this.cropView = cropView;
    }

    @Override
    protected void onDraw(Canvas c) {
        int size = Math.min(getWidth(), getHeight());
        float left = (getWidth() - size) / 2f;
        Paint p = new Paint();
        int cell = Math.max(1, size / 16);
        for (int y = 0; y < size; y += cell) {
            for (int x = 0; x < size; x += cell) {
                p.setColor(((x / cell + y / cell) & 1) == 0 ? 0xFF2A343B : 0xFF222B31);
                c.drawRect(left + x, y, left + Math.min(size, x + cell), Math.min(size, y + cell), p);
            }
        }
        Bitmap f = cropView.frame;
        if (f == null) return;
        float sec = (SystemClock.uptimeMillis() - born) / 1000f;
        c.save();
        c.translate(left, 0);
        if (clip != null && !clip.isEmpty()) {
            style.draw(c, size, clip.get((int) (sec * 8) % clip.size()), null, sec);
        } else {
            RectF r = cropView.crop;
            Rect from = new Rect(Math.round(r.left * f.getWidth()), Math.round(r.top * f.getHeight()),
                    Math.round(r.right * f.getWidth()), Math.round(r.bottom * f.getHeight()));
            if (from.width() > 0 && from.height() > 0) style.draw(c, size, f, from, sec);
        }
        c.restore();
        postInvalidateDelayed(50);
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        getParent().requestDisallowInterceptTouchEvent(true);
        int size = Math.min(getWidth(), getHeight());
        if (size == 0) return false;
        style.textX = Math.max(0, Math.min(1, (e.getX() - (getWidth() - size) / 2f) / size));
        style.textY = Math.max(0, Math.min(1, e.getY() / size));
        invalidate();
        return true;
    }
}
