package com.pulsevector.core.gfx;

/**
 * Quad batcher. All geometry is transformed on the CPU into screen pixels and handed to the
 * platform backend in large batches (one draw call per page/blend change).
 */
public final class Batch {
    private static final int MAX_QUADS = 8192;
    private RenderBackend backend;
    private final int[] verts = new int[MAX_QUADS * RenderBackend.INTS_PER_QUAD];
    private int quads;
    private int page = -1, blend = RenderBackend.BLEND_NORMAL;
    public Atlas atlas;
    public int drawCalls, quadsDrawn;

    // affine transform: sx = a*x + c*y + e ; sy = b*x + d*y + f
    private float ta = 1, tb = 0, tc = 0, td = 1, te = 0, tf = 0;
    private boolean yDown;
    private int color = 0xffffffff;
    private float alpha = 1f;
    private int packed = Col.packPremul(0xffffffff, 1f);

    private final float[] stack = new float[7 * 16];
    private int sp;

    public Batch(RenderBackend backend, Atlas atlas) {
        this.backend = backend;
        this.atlas = atlas;
    }

    /** Swaps the platform renderer (after the graphics context was recreated). */
    public void setBackend(RenderBackend b) {
        backend = b;
        quads = 0;
        page = -1;
    }

    public void begin(int w, int h, int clear) {
        drawCalls = 0;
        quadsDrawn = 0;
        backend.beginFrame(w, h, clear);
        backend.setClip(0, 0, -1, -1);
        sp = 0;
    }

    /** Clip to a rectangle given in current-transform local coordinates (axis aligned transforms only). */
    public void setClip(float x0, float y0, float x1, float y1) {
        flush();
        float ax = transformX(x0, y0), ay = transformY(x0, y0);
        float bx = transformX(x1, y1), by = transformY(x1, y1);
        int l = (int) Math.floor(Math.min(ax, bx)), r = (int) Math.ceil(Math.max(ax, bx));
        int bt = (int) Math.floor(Math.min(ay, by)), t = (int) Math.ceil(Math.max(ay, by));
        backend.setClip(l, bt, Math.max(0, r - l), Math.max(0, t - bt));
    }

    public void clearClip() {
        flush();
        backend.setClip(0, 0, -1, -1);
    }

    public void end() {
        flush();
        backend.endFrame();
    }

    public void flush() {
        if (quads > 0 && page >= 0) {
            backend.drawQuads(page, blend, verts, quads);
            drawCalls++;
            quadsDrawn += quads;
        }
        quads = 0;
    }

    // ---- state ----
    public void setTransform(float a, float b, float c, float d, float e, float f, boolean yDown) {
        ta = a; tb = b; tc = c; td = d; te = e; tf = f;
        this.yDown = yDown;
    }

    /** Pushes the current transform; translate/scale/rotate apply on top. */
    public void push() {
        int o = sp * 7;
        stack[o] = ta; stack[o + 1] = tb; stack[o + 2] = tc; stack[o + 3] = td;
        stack[o + 4] = te; stack[o + 5] = tf; stack[o + 6] = yDown ? 1 : 0;
        sp++;
    }

    public void pop() {
        sp--;
        int o = sp * 7;
        ta = stack[o]; tb = stack[o + 1]; tc = stack[o + 2]; td = stack[o + 3];
        te = stack[o + 4]; tf = stack[o + 5]; yDown = stack[o + 6] != 0;
    }

    public void translate(float x, float y) {
        te += ta * x + tc * y;
        tf += tb * x + td * y;
    }

    public void scale(float sx, float sy) {
        ta *= sx; tb *= sx; tc *= sy; td *= sy;
    }

    /** Rotate by degrees (mathematical direction of the current space). */
    public void rotate(float deg) {
        double r = Math.toRadians(deg);
        float cs = (float) Math.cos(r), sn = (float) Math.sin(r);
        float na = ta * cs + tc * sn, nb = tb * cs + td * sn;
        float nc = -ta * sn + tc * cs, nd = -tb * sn + td * cs;
        ta = na; tb = nb; tc = nc; td = nd;
    }

    public boolean isYDown() { return yDown; }

    public float transformX(float x, float y) { return ta * x + tc * y + te; }
    public float transformY(float x, float y) { return tb * x + td * y + tf; }
    public float scaleFactor() { return (float) Math.sqrt(ta * ta + tb * tb); }

    public void setColor(int argb) {
        color = argb;
        packed = Col.packPremul(color, alpha);
    }

    public void setColor(int argb, float a) {
        color = argb;
        alpha = a;
        packed = Col.packPremul(color, alpha);
    }

    public int getColor() { return color; }

    public void setAlpha(float a) {
        alpha = a;
        packed = Col.packPremul(color, alpha);
    }

    public float getAlpha() { return alpha; }

    public void setBlend(int b) {
        if (b != blend) {
            flush();
            blend = b;
        }
    }

    public int getBlend() { return blend; }

    private void usePage(int p) {
        if (p != page) {
            flush();
            page = p;
        }
        if (quads >= MAX_QUADS) flush();
    }

    // ---- primitives ----

    /** Raw quad: corners in local space, ordered top-left, top-right, bottom-right, bottom-left (image orientation). */
    public void quad(Region r, float x0, float y0, float x1, float y1, float x2, float y2, float x3, float y3,
                     int c0, int c1, int c2, int c3) {
        usePage(r.page);
        int o = quads * 20;
        int[] v = verts;
        float a = ta, b = tb, c = tc, d = td, e = te, f = tf;
        v[o] = Float.floatToRawIntBits(a * x0 + c * y0 + e);
        v[o + 1] = Float.floatToRawIntBits(b * x0 + d * y0 + f);
        v[o + 2] = Float.floatToRawIntBits(r.u0);
        v[o + 3] = Float.floatToRawIntBits(r.v0);
        v[o + 4] = c0;
        v[o + 5] = Float.floatToRawIntBits(a * x1 + c * y1 + e);
        v[o + 6] = Float.floatToRawIntBits(b * x1 + d * y1 + f);
        v[o + 7] = Float.floatToRawIntBits(r.u1);
        v[o + 8] = Float.floatToRawIntBits(r.v0);
        v[o + 9] = c1;
        v[o + 10] = Float.floatToRawIntBits(a * x2 + c * y2 + e);
        v[o + 11] = Float.floatToRawIntBits(b * x2 + d * y2 + f);
        v[o + 12] = Float.floatToRawIntBits(r.u1);
        v[o + 13] = Float.floatToRawIntBits(r.v1);
        v[o + 14] = c2;
        v[o + 15] = Float.floatToRawIntBits(a * x3 + c * y3 + e);
        v[o + 16] = Float.floatToRawIntBits(b * x3 + d * y3 + f);
        v[o + 17] = Float.floatToRawIntBits(r.u0);
        v[o + 18] = Float.floatToRawIntBits(r.v1);
        v[o + 19] = c3;
        quads++;
    }

    /** Axis-aligned image. (x,y) is the top-left in y-down spaces and bottom-left in y-up spaces. */
    public void draw(Region r, float x, float y, float w, float h) {
        int p = packed;
        if (p == 0) return;
        if (yDown) quad(r, x, y, x + w, y, x + w, y + h, x, y + h, p, p, p, p);
        else quad(r, x, y + h, x + w, y + h, x + w, y, x, y, p, p, p, p);
    }

    public void draw(String name, float x, float y, float w, float h) {
        draw(atlas.get(name), x, y, w, h);
    }

    public void rect(float x, float y, float w, float h) {
        draw(atlas.white(), x, y, w, h);
    }

    /** Vertical gradient rectangle (top color, bottom color, in image orientation). */
    public void gradient(float x, float y, float w, float h, int top, int bottom) {
        int pt = Col.packPremul(top, alpha), pb = Col.packPremul(bottom, alpha);
        Region r = atlas.white();
        if (yDown) quad(r, x, y, x + w, y, x + w, y + h, x, y + h, pt, pt, pb, pb);
        else quad(r, x, y + h, x + w, y + h, x + w, y, x, y, pt, pt, pb, pb);
    }

    public void hgradient(float x, float y, float w, float h, int left, int right) {
        int pl = Col.packPremul(left, alpha), pr = Col.packPremul(right, alpha);
        Region r = atlas.white();
        if (yDown) quad(r, x, y, x + w, y, x + w, y + h, x, y + h, pl, pr, pr, pl);
        else quad(r, x, y + h, x + w, y + h, x + w, y, x, y, pl, pr, pr, pl);
    }

    /**
     * Centered, rotated, optionally flipped image. rotDeg is clockwise as seen on screen.
     */
    public void drawCentered(Region r, float cx, float cy, float w, float h, float rotDeg, boolean flipX, boolean flipY) {
        int p = packed;
        if (p == 0) return;
        float hw = w * .5f, hh = h * .5f;
        if (flipX) hw = -hw;
        // "top" in image orientation
        float top = yDown ? -hh : hh;
        if (flipY) top = -top;
        float lx0 = -hw, ly0 = top, lx1 = hw, ly1 = top, lx2 = hw, ly2 = -top, lx3 = -hw, ly3 = -top;
        if (rotDeg != 0) {
            double rad = Math.toRadians(yDown ? rotDeg : -rotDeg);
            float cs = (float) Math.cos(rad), sn = (float) Math.sin(rad);
            float t;
            t = lx0 * cs - ly0 * sn; ly0 = lx0 * sn + ly0 * cs; lx0 = t;
            t = lx1 * cs - ly1 * sn; ly1 = lx1 * sn + ly1 * cs; lx1 = t;
            t = lx2 * cs - ly2 * sn; ly2 = lx2 * sn + ly2 * cs; lx2 = t;
            t = lx3 * cs - ly3 * sn; ly3 = lx3 * sn + ly3 * cs; lx3 = t;
        }
        quad(r, cx + lx0, cy + ly0, cx + lx1, cy + ly1, cx + lx2, cy + ly2, cx + lx3, cy + ly3, p, p, p, p);
    }

    public void drawCentered(Region r, float cx, float cy, float w, float h, float rotDeg) {
        drawCentered(r, cx, cy, w, h, rotDeg, false, false);
    }

    public void drawCentered(String name, float cx, float cy, float w, float h, float rotDeg) {
        drawCentered(atlas.get(name), cx, cy, w, h, rotDeg, false, false);
    }

    /** Thick line segment. */
    public void line(float x1, float y1, float x2, float y2, float thick) {
        float dx = x2 - x1, dy = y2 - y1;
        float len = (float) Math.sqrt(dx * dx + dy * dy);
        if (len < 1e-6f) return;
        float nx = -dy / len * thick * .5f, ny = dx / len * thick * .5f;
        int p = packed;
        quad(atlas.white(), x1 + nx, y1 + ny, x2 + nx, y2 + ny, x2 - nx, y2 - ny, x1 - nx, y1 - ny, p, p, p, p);
    }

    /** Line using a soft-edged region (stretched along the line) for glow lines. */
    public void lineTex(Region r, float x1, float y1, float x2, float y2, float thick, int c1, int c2) {
        float dx = x2 - x1, dy = y2 - y1;
        float len = (float) Math.sqrt(dx * dx + dy * dy);
        if (len < 1e-6f) return;
        float nx = -dy / len * thick * .5f, ny = dx / len * thick * .5f;
        int p1 = Col.packPremul(c1, alpha), p2 = Col.packPremul(c2, alpha);
        quad(r, x1 + nx, y1 + ny, x2 + nx, y2 + ny, x2 - nx, y2 - ny, x1 - nx, y1 - ny, p1, p2, p2, p1);
    }

    /** Rectangle outline. */
    public void rectOutline(float x, float y, float w, float h, float t) {
        rect(x, y, w, t);
        rect(x, y + h - t, w, t);
        rect(x, y + t, t, h - 2 * t);
        rect(x + w - t, y + t, t, h - 2 * t);
    }

    public Atlas atlas() { return atlas; }
}
