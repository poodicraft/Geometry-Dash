package com.pulsevector.core.gfx;

/**
 * Bitmap font with a matching blurred "glow" glyph set. Index format (lines):
 * font lineHeight base
 * g code page x y w h xoff yoff advance       (sharp glyph)
 * G code page x y w h xoff yoff               (glow glyph)
 * All metrics are in atlas pixels at the generated size (lineHeight).
 */
public final class Font {
    public static final int LEFT = 0, CENTER = 1, RIGHT = 2;

    private final Region[] glyph = new Region[128];
    private final Region[] glow = new Region[128];
    private final float[] xoff = new float[128], yoff = new float[128], adv = new float[128];
    private final float[] gxoff = new float[128], gyoff = new float[128];
    public float lineHeight = 64, base = 50;

    public Font(String index, int[] pageW, int[] pageH) {
        for (String l : index.split("\n")) {
            l = l.trim();
            if (l.length() == 0) continue;
            String[] p = l.split(" ");
            if (p[0].equals("font")) {
                lineHeight = Float.parseFloat(p[1]);
                base = Float.parseFloat(p[2]);
            } else if (p[0].equals("g") || p[0].equals("G")) {
                int code = Integer.parseInt(p[1]);
                if (code < 0 || code > 127) continue;
                int page = Integer.parseInt(p[2]);
                int x = Integer.parseInt(p[3]), y = Integer.parseInt(p[4]);
                int w = Integer.parseInt(p[5]), h = Integer.parseInt(p[6]);
                float pw = pageW[page], ph = pageH[page];
                Region r = new Region("glyph" + code, page, x / pw, y / ph, (x + w) / pw, (y + h) / ph, w, h);
                if (p[0].equals("g")) {
                    glyph[code] = r;
                    xoff[code] = Float.parseFloat(p[7]);
                    yoff[code] = Float.parseFloat(p[8]);
                    adv[code] = Float.parseFloat(p[9]);
                } else {
                    glow[code] = r;
                    gxoff[code] = Float.parseFloat(p[7]);
                    gyoff[code] = Float.parseFloat(p[8]);
                }
            }
        }
    }

    private int code(char ch) {
        int c = ch;
        if (c >= 128 || adv[c] == 0) c = '?';
        return c;
    }

    public float width(String s, float size) {
        float sc = size / lineHeight, w = 0, max = 0;
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (ch == '\n') { max = Math.max(max, w); w = 0; continue; }
            w += adv[code(ch)] * sc;
        }
        return Math.max(max, w);
    }

    /**
     * Draws text in a y-down (UI) space. y is the top of the line.
     */
    public void draw(Batch b, String s, float x, float y, float size, int align) {
        drawImpl(b, s, x, y, size, align, false);
    }

    /** Draws an additive glow behind text, then the text. */
    public void drawGlow(Batch b, String s, float x, float y, float size, int align, int glowColor, int textColor) {
        int oldBlend = b.getBlend();
        int oldColor = b.getColor();
        float oldA = b.getAlpha();
        b.setBlend(RenderBackend.BLEND_ADD);
        b.setColor(glowColor, oldA);
        drawImpl(b, s, x, y, size, align, true);
        b.setBlend(oldBlend);
        b.setColor(textColor, oldA);
        drawImpl(b, s, x, y, size, align, false);
        b.setColor(oldColor, oldA);
    }

    /** Text with a dark outline (shadow) for readability. */
    public void drawOutlined(Batch b, String s, float x, float y, float size, int align, int textColor, int outline) {
        float oldA = b.getAlpha();
        b.setColor(outline, oldA);
        float o = Math.max(1.5f, size * 0.06f);
        drawImpl(b, s, x - o, y, size, align, false);
        drawImpl(b, s, x + o, y, size, align, false);
        drawImpl(b, s, x, y - o, size, align, false);
        drawImpl(b, s, x, y + o * 1.6f, size, align, false);
        b.setColor(textColor, oldA);
        drawImpl(b, s, x, y, size, align, false);
    }

    private void drawImpl(Batch b, String s, float x, float y, float size, int align, boolean useGlow) {
        float sc = size / lineHeight;
        int start = 0;
        float ly = y;
        while (start <= s.length()) {
            int end = s.indexOf('\n', start);
            if (end < 0) end = s.length();
            String line = s.substring(start, end);
            float w = width(line, size);
            float cx = x;
            if (align == CENTER) cx = x - w / 2f;
            else if (align == RIGHT) cx = x - w;
            for (int i = 0; i < line.length(); i++) {
                int c = code(line.charAt(i));
                Region r = useGlow ? glow[c] : glyph[c];
                if (r != null) {
                    float ox = useGlow ? gxoff[c] : xoff[c];
                    float oy = useGlow ? gyoff[c] : yoff[c];
                    b.draw(r, cx + ox * sc, ly + oy * sc, r.w * sc, r.h * sc);
                }
                cx += adv[c] * sc;
            }
            ly += size * 1.15f;
            start = end + 1;
        }
    }
}
