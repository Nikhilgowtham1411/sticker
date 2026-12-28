package com.nikhil.stickerstudio;

import android.graphics.*;

/** All look settings of a sticker, plus the code that draws it. */
final class Style {
    static final String[] ANIMS = {"No animation", "Bounce", "Shake", "Pulse (zoom)", "Wiggle",
            "Blink", "Rainbow", "Typewriter", "Slide", "Spin", "Fade", "Pop", "Float", "Heartbeat", "Jitter"};
    static final String[] FONTS = {"Bold", "Black", "Serif", "Serif Italic", "Mono", "Cursive",
            "Casual", "Condensed", "Thin", "Small Caps"};

    String text = "";
    Typeface face = font(0);
    int textColor = Color.WHITE, outlineColor = Color.BLACK, borderColor = Color.WHITE;
    float textSize = 64, textX = .5f, textY = .82f, border = 0, corner = .1f;
    int anim = 0;
    boolean textBackground = false;
    boolean textShadow = true;

    static Typeface font(int i) {
        String[] fam = {"sans-serif", "sans-serif-black", "serif", "serif", "monospace", "cursive",
                "casual", "sans-serif-condensed", "sans-serif-thin", "sans-serif-smallcaps"};
        int st = Typeface.NORMAL;
        if (i == 0 || i == 5 || i == 7) st = Typeface.BOLD;
        if (i == 3) st = Typeface.BOLD_ITALIC;
        return Typeface.create(fam[i], st);
    }

    /** Draws src (already cropped) centred on a square canvas. sec drives the text animation. */
    void draw(Canvas c, int size, Bitmap src, Rect from, float sec) {
        float k = size / 512f;
        Rect s = from != null ? from : new Rect(0, 0, src.getWidth(), src.getHeight());
        float box = 496 * k;
        float scale = Math.min(box / s.width(), box / s.height());
        float w = s.width() * scale, h = s.height() * scale;
        RectF dst = new RectF((size - w) / 2, (size - h) / 2, (size + w) / 2, (size + h) / 2);
        float r = Math.min(w, h) / 2 * corner;

        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        BitmapShader shader = new BitmapShader(src, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
        Matrix m = new Matrix();
        m.setRectToRect(new RectF(s), dst, Matrix.ScaleToFit.FILL);
        shader.setLocalMatrix(m);
        p.setShader(shader);
        c.drawRoundRect(dst, r, r, p);

        if (border > 0) {
            Paint b = new Paint(Paint.ANTI_ALIAS_FLAG);
            b.setStyle(Paint.Style.STROKE);
            b.setStrokeWidth(border * k);
            b.setColor(borderColor);
            RectF in = new RectF(dst);
            in.inset(border * k / 2, border * k / 2);
            float ir = Math.max(0, r - border * k / 2);
            c.drawRoundRect(in, ir, ir, b);
        }
        drawText(c, size, k, sec);
    }

    private void drawText(Canvas c, int size, float k, float sec) {
        if (text.trim().length() == 0) return;
        float t = sec % 1f;
        double wave = Math.sin(t * Math.PI * 2);
        float dx = 0, dy = 0, zoom = 1, rot = 0;
        int alpha = 255, color = textColor;
        String shown = text;
        switch (anim) {
            case 1: dy = (float) -Math.abs(wave) * 30; break;
            case 2: dx = (float) Math.sin(t * Math.PI * 12) * 10; break;
            case 3: zoom = 1 + .18f * (float) wave; break;
            case 4: rot = 12 * (float) wave; break;
            case 5: alpha = t < .65f ? 255 : 40; break;
            case 6: color = Color.HSVToColor(new float[]{t * 360, .85f, 1f}); break;
            case 7: {
                float u = (sec % 2f) / 2f;
                if (u > .2f) {
                    int n = text.codePointCount(0, text.length());
                    int vis = Math.max(1, Math.min(n, (int) Math.ceil((u - .2f) / .6f * n)));
                    shown = text.substring(0, text.offsetByCodePoints(0, vis));
                }
                break;
            }
            case 8: dx = (float) wave * 60; break;
            case 9: rot = t * 360; break;
            case 10: alpha = (int) (70 + 185 * (0.5f + 0.5f * (float) wave)); break;
            case 11: zoom = t < .5f ? .65f + .7f * t : 1.35f - .7f * (t - .5f); break;
            case 12: dy = (float) Math.sin(t * Math.PI * 2) * 18; break;
            case 13: zoom = 1 + .12f * (float) Math.sin(t * Math.PI * 4); break;
            case 14: dx = (float) Math.sin(t * Math.PI * 20) * 5; break;
            default: break;
        }
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setTypeface(face);
        p.setTextSize(textSize * k);
        p.setTextAlign(Paint.Align.CENTER);
        float widest = 1;
        String[] full = text.split("\n");
        for (String line : full) widest = Math.max(widest, p.measureText(line));
        if (widest > size * .94f) p.setTextSize(textSize * k * size * .94f / widest);

        String[] lines = shown.split("\n");
        float lh = p.getTextSize() * 1.15f;
        float cx = textX * size, cy = textY * size;
        c.save();
        c.translate(cx + dx * k, cy + dy * k);
        c.rotate(rot);
        c.scale(zoom, zoom);
        float y = -(full.length - 1) * lh / 2 + p.getTextSize() * .35f;
        if (textBackground) {
            float widestLine = 0;
            for (String line : lines) widestLine = Math.max(widestLine, p.measureText(line));
            Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
            bg.setColor(0xB8000000);
            float pad = p.getTextSize() * .22f;
            RectF plate = new RectF(-widestLine / 2 - pad, y - p.getTextSize() * .85f - pad,
                    widestLine / 2 + pad, y + (lines.length - 1) * lh + p.getTextSize() * .25f + pad);
            c.drawRoundRect(plate, p.getTextSize() * .22f, p.getTextSize() * .22f, bg);
        }
        for (String line : lines) {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeJoin(Paint.Join.ROUND);
            p.setStrokeWidth(p.getTextSize() * .14f);
            p.setColor(outlineColor);
            p.setAlpha(outlineColor == 0 ? 0 : alpha);
            if (textShadow) p.setShadowLayer(p.getTextSize() * .12f, 0, p.getTextSize() * .06f, 0x99000000);
            c.drawText(line, 0, y, p);
            p.clearShadowLayer();
            p.setStyle(Paint.Style.FILL);
            p.setColor(color);
            if (textShadow) p.setShadowLayer(p.getTextSize() * .16f, 0, p.getTextSize() * .08f, 0xCC000000);
            p.setAlpha(alpha);
            c.drawText(line, 0, y, p);
            p.clearShadowLayer();
            y += lh;
        }
        c.restore();
    }
}
