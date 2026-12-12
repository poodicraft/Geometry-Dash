package com.pulsevector.core.ui;

import com.pulsevector.core.gfx.Batch;
import com.pulsevector.core.gfx.Col;
import com.pulsevector.core.gfx.Font;
import com.pulsevector.core.gfx.Region;
import com.pulsevector.core.gfx.RenderBackend;

import java.util.HashMap;

/**
 * Immediate-mode touch UI in a virtual space 720 units tall (y down). Widgets fire on release
 * inside, and are suppressed when the touch turned into a scroll drag.
 */
public final class Ui {
    public static final float H = 720f;
    public float W = 1280f;
    public float scale = 1f;   // pixels per UI unit

    public final Batch b;
    public final Font font;
    public NinePatch panel, panelOutline, panelGlow;
    private Region glow, white;

    // pointer state (primary pointer)
    public boolean down, pressed, released;
    public float px, py, startX, startY;
    public boolean dragging;
    private boolean consumed;
    public String active;   // id of widget holding the pointer
    public float time;

    // scroll state
    private final HashMap<String, float[]> scrolls = new HashMap<String, float[]>();
    private String scrollId;
    private float clipTop = -1e9f, clipBottom = 1e9f;

    // theme
    public static final int ACCENT = 0xff3ae8ff, ACCENT2 = 0xffff5ad7, GOOD = 0xff4cff6a, WARN = 0xffffd23a,
            BAD = 0xffff4a5a, TEXT = 0xffffffff, DIM = 0xff9aa6c8, PANEL = 0xe0101830;

    public Ui(Batch b, Font font) {
        this.b = b;
        this.font = font;
        panel = new NinePatch(b.atlas, "panel", 30);
        panelOutline = new NinePatch(b.atlas, "panel_o", 30);
        panelGlow = new NinePatch(b.atlas, "panel_g", 40);
        glow = b.atlas.get("glow");
        white = b.atlas.white();
    }

    public void resize(int pw, int ph) {
        scale = ph / H;
        W = pw / scale;
    }

    /** Sets the batch to UI space. */
    public void begin() {
        b.setTransform(scale, 0, 0, -scale, 0, H * scale, true);
        b.setBlend(RenderBackend.BLEND_NORMAL);
        b.setColor(Col.WHITE, 1f);
    }

    // ------------------------------------------------------------------ input
    public void pointerDown(float x, float y) {
        down = true;
        pressed = true;
        px = startX = x;
        py = startY = y;
        dragging = false;
        consumed = false;
        active = null;
        prevPy = y;
    }

    public void pointerMove(float x, float y) {
        px = x;
        py = y;
        if (down && (Math.abs(x - startX) > 18 || Math.abs(y - startY) > 18)) dragging = true;
    }

    public void pointerUp(float x, float y) {
        px = x;
        py = y;
        down = false;
        released = true;
    }

    /** Call at end of each frame. */
    public void endFrame(float dt) {
        pressed = false;
        if (released) {
            released = false;
            active = null;
            scrollId = null;
        }
        time += dt;
        prevPy = py;
        // inertia
        for (float[] s : scrolls.values()) {
            if (!down || s[3] == 0) {
                if (Math.abs(s[1]) > 1) {
                    s[0] += s[1] * dt;
                    s[1] *= Math.pow(0.04, dt);
                } else s[1] = 0;
            }
            if (s[0] < 0) { s[0] += (0 - s[0]) * Math.min(1, dt * 12); if (!down) s[1] = 0; }
            if (s[0] > s[2]) { s[0] += (s[2] - s[0]) * Math.min(1, dt * 12); if (!down) s[1] = 0; }
        }
    }

    /** Marks the current touch as handled (no widget will fire on release). */
    public void consume() { consumed = true; }

    public boolean inside(float x, float y, float w, float h) {
        return px >= x && px <= x + w && py >= y && py <= y + h && py >= clipTop && py <= clipBottom;
    }

    private boolean startedInside(float x, float y, float w, float h) {
        return startX >= x && startX <= x + w && startY >= y && startY <= y + h && startY >= clipTop && startY <= clipBottom;
    }

    /** Generic clickable area. */
    public boolean click(String id, float x, float y, float w, float h) {
        if (pressed && inside(x, y, w, h) && active == null) active = id;
        if (released && id.equals(active) && !dragging && !consumed && inside(x, y, w, h) && startedInside(x, y, w, h)) {
            active = null;
            return true;
        }
        return false;
    }

    public boolean held(String id) { return down && id.equals(active) && !dragging; }

    // ------------------------------------------------------------------ drawing helpers
    public void panel(float x, float y, float w, float h, int fill, int outline, float corner) {
        b.setBlend(RenderBackend.BLEND_NORMAL);
        b.setColor(fill, 1f);
        panel.draw(b, x, y, w, h, corner);
        if (outline != 0) {
            b.setBlend(RenderBackend.BLEND_ADD);
            b.setColor(outline, 0.35f);
            panelGlow.draw(b, x - corner * 0.35f, y - corner * 0.35f, w + corner * 0.7f, h + corner * 0.7f, corner * 1.35f);
            b.setBlend(RenderBackend.BLEND_NORMAL);
            b.setColor(outline, 1f);
            panelOutline.draw(b, x, y, w, h, corner);
        }
        b.setColor(Col.WHITE, 1f);
    }

    public void text(String s, float x, float y, float size, int color, int align) {
        b.setColor(color, 1f);
        font.draw(b, s, x, y, size, align);
    }

    public void textGlow(String s, float x, float y, float size, int color, int align) {
        font.drawGlow(b, s, x, y, size, align, color, 0xffffffff);
    }

    public void textOutlined(String s, float x, float y, float size, int color, int align) {
        font.drawOutlined(b, s, x, y, size, align, color, 0xcc000000);
    }

    public void icon(String name, float cx, float cy, float size, int color) {
        b.setColor(color, 1f);
        b.drawCentered(b.atlas.get(name), cx, cy, size, size, 0);
    }

    public void glow(float cx, float cy, float w, float h, int color, float a) {
        b.setBlend(RenderBackend.BLEND_ADD);
        b.setColor(color, a);
        b.drawCentered(glow, cx, cy, w, h, 0);
        b.setBlend(RenderBackend.BLEND_NORMAL);
    }

    public void rect(float x, float y, float w, float h, int color) {
        b.setColor(color, 1f);
        b.draw(white, x, y, w, h);
    }

    // ------------------------------------------------------------------ widgets
    /** Rounded text/icon button. */
    public boolean button(String id, float x, float y, float w, float h, String label, String icon, int color) {
        return button(id, x, y, w, h, label, icon, color, true);
    }

    public boolean button(String id, float x, float y, float w, float h, String label, String icon, int color, boolean enabled) {
        boolean hold = enabled && held(id) && inside(x, y, w, h);
        float sc = hold ? 0.94f : 1f;
        float cx = x + w / 2, cy = y + h / 2;
        float bw = w * sc, bh = h * sc;
        float bx = cx - bw / 2, by = cy - bh / 2;
        int c = enabled ? color : 0xff505a70;
        panel(bx, by, bw, bh, Col.lerp(0xf0101828, Col.mul(c, 0.35f), hold ? 0.7f : 0.35f), c, Math.min(26, bh * 0.35f));
        float ts = Math.min(bh * 0.42f, 34);
        if (icon != null && label != null && label.length() > 0) {
            float isz = bh * 0.55f;
            float tw = font.width(label, ts);
            float total = isz + 10 + tw;
            float sx = cx - total / 2;
            icon(icon, sx + isz / 2, cy, isz, enabled ? 0xffffffff : 0xff8890a0);
            text(label, sx + isz + 10, cy - ts * 0.58f, ts, enabled ? TEXT : 0xff8890a0, Font.LEFT);
        } else if (icon != null) {
            float isz = Math.min(bw, bh) * 0.6f;
            icon(icon, cx, cy, isz, enabled ? 0xffffffff : 0xff8890a0);
        } else if (label != null) {
            text(label, cx, cy - ts * 0.58f, ts, enabled ? TEXT : 0xff8890a0, Font.CENTER);
        }
        boolean r = click(id, x, y, w, h);
        return r && enabled;
    }

    /** Circular icon button. */
    public boolean roundButton(String id, float cx, float cy, float r, String icon, int color) {
        boolean hold = held(id) && inside(cx - r, cy - r, r * 2, r * 2);
        float sc = hold ? 0.92f : 1f;
        float rr = r * sc;
        glow(cx, cy, rr * 3.2f, rr * 3.2f, color, 0.35f + 0.1f * (float) Math.sin(time * 3));
        b.setColor(Col.lerp(0xff0c1224, Col.mul(color, 0.4f), hold ? 0.8f : 0.4f), 1f);
        b.drawCentered(b.atlas.get("circle"), cx, cy, rr * 2, rr * 2, 0);
        b.setColor(color, 1f);
        b.drawCentered(b.atlas.get("ring_thick"), cx, cy, rr * 2, rr * 2, 0);
        icon(icon, cx, cy, rr * 1.0f, 0xffffffff);
        return click(id, cx - r, cy - r, r * 2, r * 2);
    }

    public boolean toggle(String id, float x, float y, float w, float h, String label, boolean value) {
        boolean r = click(id, x, y, w, h);
        float ts = Math.min(30, h * 0.45f);
        text(label, x, y + h / 2 - ts * 0.58f, ts, TEXT, Font.LEFT);
        float sw = h * 1.6f, sh = h * 0.6f;
        float sx = x + w - sw, sy = y + (h - sh) / 2;
        panel(sx, sy, sw, sh, value ? Col.mul(GOOD, 0.45f) : 0xff202838, value ? GOOD : 0xff5a6480, sh / 2);
        float kx = value ? sx + sw - sh / 2 : sx + sh / 2;
        b.setColor(value ? 0xffffffff : 0xffaab0c0, 1f);
        b.drawCentered(b.atlas.get("circle"), kx, sy + sh / 2, sh * 0.8f, sh * 0.8f, 0);
        return r;
    }

    /** Horizontal slider; returns the new value in [0,1]. */
    public float slider(String id, float x, float y, float w, float h, String label, float value, String valueText) {
        float ts = Math.min(30, h * 0.42f);
        text(label, x, y, ts, TEXT, Font.LEFT);
        if (valueText != null) text(valueText, x + w, y, ts, DIM, Font.RIGHT);
        float ty = y + h * 0.72f;
        float tx0 = x + 14, tx1 = x + w - 14;
        if (pressed && inside(x, y + h * 0.4f, w, h * 0.6f) && active == null) active = id;
        if (down && id.equals(active)) {
            value = Math.max(0, Math.min(1, (px - tx0) / (tx1 - tx0)));
            dragging = false;
        }
        rect(tx0, ty - 3, tx1 - tx0, 6, 0xff303a58);
        rect(tx0, ty - 3, (tx1 - tx0) * value, 6, ACCENT);
        float kx = tx0 + (tx1 - tx0) * value;
        glow(kx, ty, 60, 60, ACCENT, 0.4f);
        b.setColor(0xffffffff, 1f);
        b.drawCentered(b.atlas.get("circle"), kx, ty, 26, 26, 0);
        return value;
    }

    public boolean sliderActive(String id) { return down && id.equals(active); }

    // ------------------------------------------------------------------ scrolling
    /**
     * Begins a vertical scroll region. Returns the scroll offset to subtract from content y.
     */
    public float beginScroll(String id, float x, float y, float w, float h, float contentH) {
        float[] s = scrolls.get(id);
        if (s == null) {
            s = new float[]{0, 0, 0, 0};
            scrolls.put(id, s);
        }
        s[2] = Math.max(0, contentH - h);
        boolean inArea = startX >= x && startX <= x + w && startY >= y && startY <= y + h;
        if (down && inArea && dragging && (scrollId == null || scrollId.equals(id))) {
            scrollId = id;
            float dy = prevPy - py;
            s[0] += dy;
            s[1] = dy / Math.max(1e-3f, lastDt);
            s[3] = 1;
        } else s[3] = 0;
        clipTop = y;
        clipBottom = y + h;
        b.setClip(x, y, x + w, y + h);
        return s[0];
    }

    public void endScroll() {
        b.clearClip();
        clipTop = -1e9f;
        clipBottom = 1e9f;
    }

    public void setScroll(String id, float v) {
        float[] s = scrolls.get(id);
        if (s != null) { s[0] = v; s[1] = 0; }
    }

    private float prevPy, lastDt = 1 / 60f;

    /** Call at the start of a frame (before widgets). */
    public void beginFrame(float dt) {
        lastDt = dt;
    }

    // ------------------------------------------------------------------ misc
    public void progressBar(float x, float y, float w, float h, float v, int color) {
        panel(x, y, w, h, 0xff141c30, 0xff3a4462, h / 2);
        if (v > 0) {
            float fw = Math.max(h, w * Math.min(1, v));
            b.setColor(color, 1f);
            panel.draw(b, x, y, fw, h, h / 2);
        }
    }

    public void dim(float a) {
        b.setColor(0xff000000, a);
        b.draw(white, 0, 0, W, H);
        b.setColor(Col.WHITE, 1f);
    }
}
