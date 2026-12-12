package com.pulsevector.desktop;

import com.pulsevector.core.gfx.RenderBackend;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;

/** Software rasterizer implementing the engine's backend contract (for tests and screenshots). */
public final class SoftBackend implements RenderBackend {
    private final int[][] pages;
    private final int[] pw, ph;
    public int w, h;
    public float[] fb; // premultiplied rgba, row 0 = top
    private int clipX0, clipY0, clipX1, clipY1;
    public long quadCount;

    public SoftBackend(String assetDir, String[] files) throws Exception {
        pages = new int[files.length][];
        pw = new int[files.length];
        ph = new int[files.length];
        for (int i = 0; i < files.length; i++) {
            BufferedImage im = ImageIO.read(new File(assetDir, files[i]));
            pw[i] = im.getWidth();
            ph[i] = im.getHeight();
            int[] px = im.getRGB(0, 0, pw[i], ph[i], null, 0, pw[i]);
            // premultiply
            for (int k = 0; k < px.length; k++) {
                int a = px[k] >>> 24;
                int r = ((px[k] >> 16) & 255) * a / 255, g = ((px[k] >> 8) & 255) * a / 255, b = (px[k] & 255) * a / 255;
                px[k] = (a << 24) | (r << 16) | (g << 8) | b;
            }
            pages[i] = px;
        }
    }

    public void beginFrame(int width, int height, int clear) {
        if (fb == null || w != width || h != height) {
            w = width;
            h = height;
            fb = new float[w * h * 4];
        }
        float a = (clear >>> 24) / 255f;
        float r = ((clear >> 16) & 255) / 255f * a, g = ((clear >> 8) & 255) / 255f * a, b = (clear & 255) / 255f * a;
        for (int i = 0; i < w * h; i++) {
            fb[i * 4] = r; fb[i * 4 + 1] = g; fb[i * 4 + 2] = b; fb[i * 4 + 3] = a;
        }
        setClip(0, 0, -1, -1);
        quadCount = 0;
    }

    public void setClip(int x, int y, int cw, int chh) {
        if (cw < 0) { clipX0 = 0; clipY0 = 0; clipX1 = w; clipY1 = h; return; }
        clipX0 = Math.max(0, x);
        clipX1 = Math.min(w, x + cw);
        // convert y-up to row space
        clipY0 = Math.max(0, h - (y + chh));
        clipY1 = Math.min(h, h - y);
    }

    /** When false, frames are not rasterized (fast headless playback). */
    public boolean enabled = true;

    public void drawQuads(int page, int blend, int[] v, int n) {
        quadCount += n;
        if (!enabled) return;
        for (int q = 0; q < n; q++) {
            int o = q * INTS_PER_QUAD;
            tri(page, blend, v, o, o + 5, o + 10);
            tri(page, blend, v, o, o + 10, o + 15);
        }
    }

    private void tri(int page, int blend, int[] v, int i0, int i1, int i2) {
        float x0 = Float.intBitsToFloat(v[i0]), y0 = h - Float.intBitsToFloat(v[i0 + 1]);
        float x1 = Float.intBitsToFloat(v[i1]), y1 = h - Float.intBitsToFloat(v[i1 + 1]);
        float x2 = Float.intBitsToFloat(v[i2]), y2 = h - Float.intBitsToFloat(v[i2 + 1]);
        float area = (x1 - x0) * (y2 - y0) - (x2 - x0) * (y1 - y0);
        if (Math.abs(area) < 1e-6f) return;
        int minX = Math.max(clipX0, (int) Math.floor(Math.min(x0, Math.min(x1, x2))));
        int maxX = Math.min(clipX1 - 1, (int) Math.ceil(Math.max(x0, Math.max(x1, x2))));
        int minY = Math.max(clipY0, (int) Math.floor(Math.min(y0, Math.min(y1, y2))));
        int maxY = Math.min(clipY1 - 1, (int) Math.ceil(Math.max(y0, Math.max(y1, y2))));
        if (minX > maxX || minY > maxY) return;
        float u0 = Float.intBitsToFloat(v[i0 + 2]), v0 = Float.intBitsToFloat(v[i0 + 3]);
        float u1 = Float.intBitsToFloat(v[i1 + 2]), v1 = Float.intBitsToFloat(v[i1 + 3]);
        float u2 = Float.intBitsToFloat(v[i2 + 2]), v2 = Float.intBitsToFloat(v[i2 + 3]);
        float[] c0 = unpack(v[i0 + 4]), c1 = unpack(v[i1 + 4]), c2 = unpack(v[i2 + 4]);
        int[] tex = pages[page];
        int tw = pw[page], th = ph[page];
        float inv = 1f / area;
        for (int y = minY; y <= maxY; y++) {
            float py = y + 0.5f;
            for (int x = minX; x <= maxX; x++) {
                float px = x + 0.5f;
                float w0 = ((x1 - px) * (y2 - py) - (x2 - px) * (y1 - py)) * inv;
                float w1 = ((x2 - px) * (y0 - py) - (x0 - px) * (y2 - py)) * inv;
                float w2 = 1 - w0 - w1;
                if (w0 < -1e-5f || w1 < -1e-5f || w2 < -1e-5f) continue;
                float u = w0 * u0 + w1 * u1 + w2 * u2, vv = w0 * v0 + w1 * v1 + w2 * v2;
                // bilinear sample
                float fx = u * tw - 0.5f, fy = vv * th - 0.5f;
                int ix = (int) Math.floor(fx), iy = (int) Math.floor(fy);
                float ax = fx - ix, ay = fy - iy;
                float sr = 0, sg = 0, sb = 0, sa = 0;
                for (int k = 0; k < 4; k++) {
                    int sx = Math.max(0, Math.min(tw - 1, ix + (k & 1))), sy = Math.max(0, Math.min(th - 1, iy + (k >> 1)));
                    float wt = ((k & 1) == 1 ? ax : 1 - ax) * ((k >> 1) == 1 ? ay : 1 - ay);
                    int p = tex[sy * tw + sx];
                    sa += (p >>> 24) * wt; sr += ((p >> 16) & 255) * wt; sg += ((p >> 8) & 255) * wt; sb += (p & 255) * wt;
                }
                float cr = w0 * c0[0] + w1 * c1[0] + w2 * c2[0];
                float cg = w0 * c0[1] + w1 * c1[1] + w2 * c2[1];
                float cb = w0 * c0[2] + w1 * c1[2] + w2 * c2[2];
                float ca = w0 * c0[3] + w1 * c1[3] + w2 * c2[3];
                float r = sr / 255f * cr, g = sg / 255f * cg, b = sb / 255f * cb, a = sa / 255f * ca;
                int fo = (y * w + x) * 4;
                if (blend == BLEND_ADD) {
                    fb[fo] += r; fb[fo + 1] += g; fb[fo + 2] += b; fb[fo + 3] += a;
                } else {
                    float k = 1 - a;
                    fb[fo] = r + fb[fo] * k; fb[fo + 1] = g + fb[fo + 1] * k; fb[fo + 2] = b + fb[fo + 2] * k; fb[fo + 3] = a + fb[fo + 3] * k;
                }
            }
        }
    }

    private static float[] unpack(int c) {
        return new float[]{(c & 255) / 255f, ((c >> 8) & 255) / 255f, ((c >> 16) & 255) / 255f, ((c >>> 24)) / 255f};
    }

    public void endFrame() { }

    public BufferedImage image() {
        BufferedImage im = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        int[] px = new int[w * h];
        for (int i = 0; i < px.length; i++) {
            int r = (int) Math.min(255, fb[i * 4] * 255), g = (int) Math.min(255, fb[i * 4 + 1] * 255), b = (int) Math.min(255, fb[i * 4 + 2] * 255);
            px[i] = (r << 16) | (g << 8) | b;
        }
        im.setRGB(0, 0, w, h, px, 0, w);
        return im;
    }

    public void save(String path) throws Exception {
        ImageIO.write(image(), "png", new File(path));
    }
}
