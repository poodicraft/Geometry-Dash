package com.pulsevector.core.render;

import com.pulsevector.core.gfx.Batch;
import com.pulsevector.core.gfx.Col;
import com.pulsevector.core.gfx.Region;
import com.pulsevector.core.gfx.RenderBackend;

/** Animated, music-reactive parallax backgrounds and grounds. */
public final class Background {
    public static final String[] NAMES = {"Horizon Grid", "Drift Cubes", "Circuit", "Starfield", "Waves", "Pillars"};
    public static final String[] GROUND_NAMES = {"Tiles", "Lines", "Hex", "Plain"};

    private Region white, glow, sq, tri, dot, lineGlow, groundTile0, groundTile1, groundTile2, ring, diamond;

    public void init(Batch b) {
        white = b.atlas.white();
        glow = b.atlas.get("glow");
        sq = b.atlas.get("bg_square");
        tri = b.atlas.get("bg_tri");
        dot = b.atlas.get("p_dot");
        lineGlow = b.atlas.get("line_glow");
        groundTile0 = b.atlas.get("ground_0");
        groundTile1 = b.atlas.get("ground_1");
        groundTile2 = b.atlas.get("ground_2");
        ring = b.atlas.get("ring");
        diamond = b.atlas.get("p_diamond");
    }

    private static float hash(int i) {
        int h = i * 374761393 + 668265263;
        h = (h ^ (h >>> 13)) * 1274126177;
        return ((h ^ (h >>> 16)) & 0xffff) / 65535f;
    }

    /**
     * Draws the background in screen space (y up pixels).
     * @param scroll horizontal camera position (blocks) for parallax
     */
    public void draw(Batch b, int style, int bg, float scroll, float scrollY, float time, float pulse, int w, int h) {
        b.setTransform(1, 0, 0, 1, 0, 0, false);
        b.setBlend(RenderBackend.BLEND_NORMAL);
        int top = Col.mul(bg, 0.55f + 0.1f * pulse);
        int bottom = Col.mul(bg, 1.05f + 0.15f * pulse);
        b.setColor(Col.WHITE, 1f);
        b.gradient(0, 0, w, h, top, bottom);
        float u = h / 11f; // block size in pixels
        b.setBlend(RenderBackend.BLEND_ADD);
        int light = Col.lerp(bg, 0xffffffff, 0.35f);
        switch (style) {
            case 0: { // horizon grid
                float hy = h * 0.42f;
                b.setColor(light, 0.25f + 0.25f * pulse);
                b.drawCentered(glow, w / 2f, hy, w * 1.6f, h * 0.5f, 0);
                b.setColor(light, 0.18f + 0.12f * pulse);
                float sp = u * 2.2f;
                float off = -((scroll * u * 0.3f) % sp);
                // vertical converging lines
                for (int i = -12; i <= 12; i++) {
                    float xb = w / 2f + i * sp * 2.2f + off * 2.2f;
                    float xt = w / 2f + (i * sp * 2.2f + off * 2.2f) * 0.15f;
                    b.line(xb, 0, xt, hy, 2f);
                }
                // horizontal lines with perspective
                float t = (time * 0.6f) % 1f;
                for (int i = 0; i < 9; i++) {
                    float z = (i + 1 - t) / 9f;
                    float yy = hy * z * z;
                    b.setColor(light, (0.08f + 0.2f * (1 - z)) * (1 + pulse * 0.6f));
                    b.rect(0, yy - 1, w, 2);
                }
                break;
            }
            case 1: { // drifting cubes
                for (int layer = 0; layer < 2; layer++) {
                    float par = layer == 0 ? 0.08f : 0.18f;
                    float size = u * (layer == 0 ? 1.4f : 2.6f);
                    int cnt = 14;
                    float span = w + size * 4;
                    for (int i = 0; i < cnt; i++) {
                        float px = (hash(i * 7 + layer) * span - scroll * u * par - time * u * 0.3f * (layer + 1)) % span;
                        if (px < 0) px += span;
                        px -= size * 2;
                        float py = hash(i * 13 + layer * 3) * h + (float) Math.sin(time * 0.5 + i) * u * 0.3f - scrollY * u * par;
                        py = ((py % h) + h) % h;
                        float a = (layer == 0 ? 0.12f : 0.2f) * (0.7f + 0.6f * pulse);
                        b.setColor(light, a);
                        b.drawCentered(sq, px, py, size, size, time * 20f * (i % 2 == 0 ? 1 : -1) + i * 30);
                    }
                }
                break;
            }
            case 2: { // circuit
                float sp = u * 3f;
                float off = (scroll * u * 0.15f) % sp;
                b.setColor(light, 0.1f + 0.08f * pulse);
                for (float xx = -off; xx < w + sp; xx += sp) b.rect(xx, 0, 2, h);
                for (int j = 0; j < 6; j++) b.rect(0, j * sp * 0.75f + sp * 0.3f, w, 2);
                for (int i = 0; i < 22; i++) {
                    float px = (hash(i * 3) * (w + sp * 4) - scroll * u * 0.15f) % (w + sp * 4);
                    if (px < 0) px += w + sp * 4;
                    float py = (int) (hash(i * 5) * 6) * sp * 0.75f + sp * 0.3f;
                    float blink = 0.5f + 0.5f * (float) Math.sin(time * 3 + i);
                    b.setColor(light, 0.25f * blink + 0.3f * pulse);
                    b.drawCentered(dot, px, py, u * 0.6f, u * 0.6f, 0);
                }
                break;
            }
            case 3: { // starfield
                for (int i = 0; i < 90; i++) {
                    float par = 0.02f + hash(i * 11) * 0.2f;
                    float px = (hash(i) * (w + 40) - scroll * u * par) % (w + 40);
                    if (px < 0) px += w + 40;
                    float py = hash(i * 17) * h;
                    float tw = 0.5f + 0.5f * (float) Math.sin(time * (1 + hash(i * 3) * 3) + i);
                    float s = u * (0.08f + par * 0.6f);
                    b.setColor(0xffffffff, (0.2f + 0.5f * tw) * (0.6f + 0.4f * pulse));
                    b.drawCentered(dot, px, py, s * 3, s * 3, 0);
                }
                b.setColor(light, 0.12f + 0.1f * pulse);
                b.drawCentered(glow, w * 0.75f, h * 0.7f, h * 1.2f, h * 1.2f, 0);
                break;
            }
            case 4: { // waves
                for (int layer = 0; layer < 4; layer++) {
                    float par = 0.05f + layer * 0.05f;
                    float base = h * (0.25f + layer * 0.13f);
                    float amp = u * (0.6f + layer * 0.2f);
                    b.setColor(light, 0.06f + 0.04f * layer + 0.06f * pulse);
                    float step = w / 48f;
                    for (int i = 0; i < 48; i++) {
                        float x0 = i * step, x1 = x0 + step;
                        float y0 = base + (float) Math.sin((x0 + scroll * u * par) / (u * 3) + time * (0.6f + layer * 0.2f)) * amp;
                        float y1 = base + (float) Math.sin((x1 + scroll * u * par) / (u * 3) + time * (0.6f + layer * 0.2f)) * amp;
                        b.line(x0, y0, x1, y1, 3f);
                        b.quad(white, x0, y0, x1, y1, x1, 0, x0, 0, Col.packPremul(light, 0.03f), Col.packPremul(light, 0.03f), 0, 0);
                    }
                }
                break;
            }
            default: { // pillars
                for (int layer = 0; layer < 3; layer++) {
                    float par = 0.06f + layer * 0.08f;
                    float pw = u * (1.2f + layer * 0.6f);
                    float span = w + pw * 6;
                    for (int i = 0; i < 9; i++) {
                        float px = (hash(i * 19 + layer * 5) * span - scroll * u * par) % span;
                        if (px < 0) px += span;
                        px -= pw * 3;
                        float ph = h * (0.25f + hash(i * 23 + layer) * 0.5f) * (0.9f + 0.1f * pulse);
                        b.setColor(light, 0.05f + layer * 0.04f);
                        b.rect(px, 0, pw, ph);
                        b.setColor(light, 0.2f + 0.2f * pulse);
                        b.rect(px, ph - 3, pw, 3);
                    }
                }
                break;
            }
        }
        b.setBlend(RenderBackend.BLEND_NORMAL);
        b.setColor(Col.WHITE, 1f);
    }

    /** Draws ground (and ceiling when bounded) in world space. */
    public void drawGround(Batch b, int style, int groundColor, int lineColor, float left, float right, float floorY,
                           float ceilY, boolean bounded, float bottomView, float topView, float pulse, float glowAmount) {
        drawSurface(b, style, groundColor, lineColor, left, right, floorY, -1, Math.min(floorY - 1, bottomView - 1), pulse, glowAmount);
        if (bounded && ceilY < 1e8f) drawSurface(b, style, groundColor, lineColor, left, right, ceilY, 1, Math.max(ceilY + 1, topView + 1), pulse, glowAmount);
    }

    private void drawSurface(Batch b, int style, int gc, int lc, float left, float right, float y, int dir, float far,
                             float pulse, float glowAmount) {
        b.setBlend(RenderBackend.BLEND_NORMAL);
        float y0 = Math.min(y, far), y1 = Math.max(y, far);
        int dark = Col.mul(gc, 0.45f);
        b.setColor(Col.WHITE, 1f);
        if (dir < 0) b.gradient(left, y0, right - left, y1 - y0, gc, dark);
        else b.gradient(left, y0, right - left, y1 - y0, dark, gc);
        // tiles
        Region tile = style == 1 ? groundTile1 : (style == 2 ? groundTile2 : groundTile0);
        if (style != 3) {
            float ts = 4f;
            float start = (float) Math.floor(left / ts) * ts;
            b.setBlend(RenderBackend.BLEND_ADD);
            b.setColor(Col.lerp(gc, 0xffffffff, 0.3f), 0.35f);
            for (float x = start; x < right; x += ts) {
                if (dir < 0) b.draw(tile, x, y - ts, ts, ts);
                else b.drawCentered(tile, x + ts / 2, y + ts / 2, ts, ts, 0, false, true);
            }
        }
        // glowing line
        b.setBlend(RenderBackend.BLEND_ADD);
        float cx = (left + right) / 2f;
        b.setColor(lc, (0.35f + 0.3f * pulse) * glowAmount);
        b.drawCentered(lineGlow, cx, y, right - left, 1.2f, 0);
        b.setBlend(RenderBackend.BLEND_NORMAL);
        b.setColor(lc, 1f);
        b.rect(left, y - 0.035f, right - left, 0.07f);
        b.setColor(Col.WHITE, 1f);
    }
}
