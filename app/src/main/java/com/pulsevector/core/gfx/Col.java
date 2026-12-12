package com.pulsevector.core.gfx;

/** Color helpers. Colors are non-premultiplied ARGB ints. */
public final class Col {
    private Col() {}

    public static final int WHITE = 0xffffffff, BLACK = 0xff000000, CLEAR = 0x00000000;

    public static int argb(int a, int r, int g, int b) {
        return (clamp8(a) << 24) | (clamp8(r) << 16) | (clamp8(g) << 8) | clamp8(b);
    }

    public static int rgb(int r, int g, int b) { return argb(255, r, g, b); }

    public static int rgbf(float r, float g, float b) {
        return argb(255, (int) (r * 255 + .5f), (int) (g * 255 + .5f), (int) (b * 255 + .5f));
    }

    public static int clamp8(int v) { return v < 0 ? 0 : (v > 255 ? 255 : v); }

    public static int a(int c) { return c >>> 24; }
    public static int r(int c) { return (c >> 16) & 255; }
    public static int g(int c) { return (c >> 8) & 255; }
    public static int b(int c) { return c & 255; }

    public static int withAlpha(int c, float alpha) {
        int a = (int) (a(c) * alpha + .5f);
        return (clamp8(a) << 24) | (c & 0xffffff);
    }

    public static int lerp(int c1, int c2, float t) {
        if (t <= 0) return c1;
        if (t >= 1) return c2;
        return argb((int) (a(c1) + (a(c2) - a(c1)) * t + .5f),
                (int) (r(c1) + (r(c2) - r(c1)) * t + .5f),
                (int) (g(c1) + (g(c2) - g(c1)) * t + .5f),
                (int) (b(c1) + (b(c2) - b(c1)) * t + .5f));
    }

    public static int mul(int c, float f) {
        return argb(a(c), (int) (r(c) * f), (int) (g(c) * f), (int) (b(c) * f));
    }

    public static int add(int c1, int c2) {
        return argb(Math.max(a(c1), a(c2)), r(c1) + r(c2), g(c1) + g(c2), b(c1) + b(c2));
    }

    /** h in [0,360), s,v in [0,1]. */
    public static int hsv(float h, float s, float v) {
        h = ((h % 360f) + 360f) % 360f;
        float c = v * s, x = c * (1 - Math.abs((h / 60f) % 2 - 1)), m = v - c;
        float r, g, b;
        if (h < 60) { r = c; g = x; b = 0; }
        else if (h < 120) { r = x; g = c; b = 0; }
        else if (h < 180) { r = 0; g = c; b = x; }
        else if (h < 240) { r = 0; g = x; b = c; }
        else if (h < 300) { r = x; g = 0; b = c; }
        else { r = c; g = 0; b = x; }
        return rgbf(r + m, g + m, b + m);
    }

    /** Returns {h, s, v}. */
    public static float[] toHsv(int c) {
        float r = r(c) / 255f, g = g(c) / 255f, b = b(c) / 255f;
        float max = Math.max(r, Math.max(g, b)), min = Math.min(r, Math.min(g, b));
        float d = max - min, h;
        if (d == 0) h = 0;
        else if (max == r) h = 60 * (((g - b) / d) % 6);
        else if (max == g) h = 60 * ((b - r) / d + 2);
        else h = 60 * ((r - g) / d + 4);
        if (h < 0) h += 360;
        return new float[]{h, max == 0 ? 0 : d / max, max};
    }

    /** Premultiplied, packed for the GPU (A,B,G,R byte order in an int). */
    public static int packPremul(int c, float alpha) {
        float a = (c >>> 24) / 255f * alpha;
        if (a <= 0) return 0;
        if (a > 1) a = 1;
        int ia = (int) (a * 255 + .5f);
        int r = (int) (((c >> 16) & 255) * a + .5f);
        int g = (int) (((c >> 8) & 255) * a + .5f);
        int b = (int) ((c & 255) * a + .5f);
        return (ia << 24) | (b << 16) | (g << 8) | r;
    }

    public static String toHex(int c) {
        String s = Integer.toHexString(c & 0xffffff);
        while (s.length() < 6) s = "0" + s;
        return s;
    }

    public static int parseHex(String s, int def) {
        try {
            return 0xff000000 | (int) Long.parseLong(s.trim(), 16);
        } catch (Exception e) {
            return def;
        }
    }
}
