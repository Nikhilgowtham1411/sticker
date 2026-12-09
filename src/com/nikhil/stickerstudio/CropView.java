package com.nikhil.stickerstudio;

import android.content.Context;
import android.graphics.*;
import android.view.MotionEvent;
import android.view.View;

/** Source frame with a movable, resizable crop box. */
final class CropView extends View {
    Bitmap frame;
    /** Crop box in 0..1 source coordinates. */
    final RectF crop = new RectF(0, 0, 1, 1);
    /** Wanted width/height in pixels; 0 means free. */
    float ratio = 1;
    Runnable changed;
    private final RectF img = new RectF();
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private float lastX, lastY;
    private boolean resizing;

    CropView(Context c) {
        super(c);
    }

    void setFrame(Bitmap b) {
        frame = b;
        invalidate();
    }

    /** Largest centred box with the current ratio. */
    void reset() {
        if (frame == null) return;
        float w = 1, h = 1;
        if (ratio > 0) {
            float src = frame.getWidth() / (float) frame.getHeight();
            if (ratio > src) h = src / ratio;
            else w = ratio / src;
        }
        crop.set((1 - w) / 2, (1 - h) / 2, (1 + w) / 2, (1 + h) / 2);
        invalidate();
        if (changed != null) changed.run();
    }

    @Override
    protected void onDraw(Canvas c) {
        if (frame == null) {
            p.setColor(0xFF9AA5AD);
            p.setTextSize(getHeight() / 16f);
            p.setTextAlign(Paint.Align.CENTER);
            c.drawText("Video / photo select cheyandi", getWidth() / 2f, getHeight() / 2f, p);
            return;
        }
        float k = Math.min(getWidth() / (float) frame.getWidth(), getHeight() / (float) frame.getHeight());
        float w = frame.getWidth() * k, h = frame.getHeight() * k;
        img.set((getWidth() - w) / 2, (getHeight() - h) / 2, (getWidth() + w) / 2, (getHeight() + h) / 2);
        c.drawBitmap(frame, null, img, p);
        RectF b = box();
        p.setColor(0xA0000000);
        c.drawRect(img.left, img.top, img.right, b.top, p);
        c.drawRect(img.left, b.bottom, img.right, img.bottom, p);
        c.drawRect(img.left, b.top, b.left, b.bottom, p);
        c.drawRect(b.right, b.top, img.right, b.bottom, p);
        p.setColor(0xFF25D366);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(5);
        c.drawRect(b, p);
        p.setStyle(Paint.Style.FILL);
        c.drawCircle(b.right, b.bottom, 24, p);
    }

    private RectF box() {
        return new RectF(img.left + crop.left * img.width(), img.top + crop.top * img.height(),
                img.left + crop.right * img.width(), img.top + crop.bottom * img.height());
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (frame == null || img.width() == 0) return false;
        getParent().requestDisallowInterceptTouchEvent(true);
        float x = e.getX(), y = e.getY();
        if (e.getAction() == MotionEvent.ACTION_DOWN) {
            RectF b = box();
            resizing = Math.hypot(x - b.right, y - b.bottom) < 90;
        } else if (e.getAction() == MotionEvent.ACTION_MOVE) {
            float dx = (x - lastX) / img.width(), dy = (y - lastY) / img.height();
            if (resizing) {
                float w = Math.max(.1f, Math.min(1 - crop.left, crop.width() + dx));
                float h = Math.max(.1f, Math.min(1 - crop.top, crop.height() + dy));
                if (ratio > 0) {
                    float k = frame.getWidth() / (float) frame.getHeight() / ratio;
                    h = w * k;
                    if (h > 1 - crop.top) {
                        h = 1 - crop.top;
                        w = h / k;
                    }
                }
                crop.right = crop.left + w;
                crop.bottom = crop.top + h;
            } else {
                crop.offset(Math.max(-crop.left, Math.min(1 - crop.right, dx)),
                        Math.max(-crop.top, Math.min(1 - crop.bottom, dy)));
            }
            invalidate();
            if (changed != null) changed.run();
        }
        lastX = x;
        lastY = y;
        return true;
    }
}
