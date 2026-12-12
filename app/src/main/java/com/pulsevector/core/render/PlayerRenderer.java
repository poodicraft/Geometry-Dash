package com.pulsevector.core.render;

import com.pulsevector.core.game.Objs;
import com.pulsevector.core.game.Player;
import com.pulsevector.core.gfx.Batch;
import com.pulsevector.core.gfx.Col;
import com.pulsevector.core.gfx.Region;
import com.pulsevector.core.gfx.RenderBackend;

/** Draws player icons (all modes) with layered colors, glow and trails. */
public final class PlayerRenderer {
    private Batch batch;
    private Region glow, white, leg, dot;
    public final int[] icon = new int[8];
    public int color1 = 0xff4cff6a, color2 = 0xff3ae8ff;
    public boolean glowOn = true;

    // wave trail ring buffer per player
    private static final int TRAIL = 220;
    private final float[][] tx = new float[2][TRAIL], ty = new float[2][TRAIL];
    private final int[] tHead = new int[2], tLen = new int[2];
    private float particleTimer;

    public void init(Batch b) {
        batch = b;
        glow = b.atlas.get("glow");
        white = b.atlas.white();
        leg = b.atlas.get("leg");
        dot = b.atlas.get("p_dot");
    }

    public static String iconName(int mode, int idx) {
        return "ic_" + Objs.MODE_KEYS[mode] + "_" + idx;
    }

    public void resetTrails() {
        tLen[0] = tLen[1] = 0;
    }

    public void addTrailPoint(int which, float x, float y) {
        int h = (tHead[which] + 1) % TRAIL;
        tHead[which] = h;
        tx[which][h] = x;
        ty[which][h] = y;
        if (tLen[which] < TRAIL) tLen[which]++;
    }

    public void drawWaveTrail(Batch b, int which, float headX, float headY, int col, float width) {
        int len = tLen[which];
        if (len < 2) return;
        b.setBlend(RenderBackend.BLEND_ADD);
        float px = headX, py = headY;
        int h = tHead[which];
        for (int k = 0; k < len; k++) {
            int i = (h - k + TRAIL) % TRAIL;
            float x = tx[which][i], y = ty[which][i];
            float a = 1f - k / (float) len;
            b.setColor(col, a * 0.35f);
            b.line(px, py, x, y, width * 2.2f);
            b.setColor(0xffffffff, a * 0.8f);
            b.line(px, py, x, y, width * 0.6f);
            px = x;
            py = y;
        }
        b.setBlend(RenderBackend.BLEND_NORMAL);
    }

    /** Draws an icon in any space (centered). Used by menus too. size = cube size in current units. */
    public void drawIcon(Batch b, int mode, int idx, float cx, float cy, float size, float rot, boolean flipX, boolean flipY,
                         int c1, int c2, boolean glowEnabled, float alpha, float anim) {
        float w = size, h = size;
        if (mode == Objs.SHIP || mode == Objs.UFO || mode == Objs.SWING) { w = size * 1.45f; h = size * 1.05f; }
        if (mode == Objs.WAVE) { w = size * 1.0f; h = size * 1.0f; }
        String base = iconName(mode, idx);
        if (glowEnabled) {
            b.setBlend(RenderBackend.BLEND_ADD);
            b.setColor(c1, 0.45f * alpha);
            b.drawCentered(glow, cx, cy, w * 2.2f, h * 2.2f, 0);
            b.setBlend(RenderBackend.BLEND_NORMAL);
        }
        if (mode == Objs.ROBOT || mode == Objs.SPIDER) {
            drawWalker(b, mode, idx, cx, cy, size, flipX, flipY, c1, c2, alpha, anim);
            return;
        }
        b.setColor(c1, alpha);
        b.drawCentered(b.atlas.get(base + "_p"), cx, cy, w, h, rot, flipX, flipY);
        b.setColor(c2, alpha);
        b.drawCentered(b.atlas.get(base + "_s"), cx, cy, w, h, rot, flipX, flipY);
        b.setColor(0xffffffff, alpha);
        b.drawCentered(b.atlas.get(base + "_o"), cx, cy, w, h, rot, flipX, flipY);
    }

    private void drawWalker(Batch b, int mode, int idx, float cx, float cy, float size, boolean flipX, boolean flipY,
                            int c1, int c2, float alpha, float anim) {
        String base = iconName(mode, idx);
        boolean yd = b.isYDown();
        float up = (flipY ? -1 : 1) * (yd ? -1 : 1);
        float bodyY = cy + up * size * 0.14f;
        float bw = size * 1.05f, bh = size * 0.78f;
        // legs
        b.setColor(c2, alpha);
        float t = anim * 6.283f;
        float footY = cy - up * size * 0.5f;
        if (mode == Objs.ROBOT) {
            for (int k = 0; k < 2; k++) {
                float ph = t + k * 3.1416f;
                float hipX = cx + (k == 0 ? -0.18f : 0.18f) * size * (flipX ? -1 : 1);
                float hipY = bodyY - up * bh * 0.35f;
                float footX = hipX + (float) Math.sin(ph) * size * 0.22f;
                float lift = Math.max(0, (float) Math.cos(ph)) * size * 0.12f;
                float fy = footY + up * lift;
                float kneeX = (hipX + footX) / 2 + size * 0.08f * (flipX ? -1 : 1);
                float kneeY = (hipY + fy) / 2;
                b.line(hipX, hipY, kneeX, kneeY, size * 0.16f);
                b.line(kneeX, kneeY, footX, fy, size * 0.14f);
                b.drawCentered(white, footX + size * 0.06f * (flipX ? -1 : 1), fy + up * size * 0.04f, size * 0.26f, size * 0.09f, 0);
            }
        } else {
            for (int k = 0; k < 4; k++) {
                float side = k < 2 ? -1 : 1;
                float ph = t * 1.4f + k * 1.6f;
                float hipX = cx + side * size * 0.2f;
                float hipY = bodyY - up * bh * 0.2f;
                float footX = cx + side * size * (0.42f + 0.1f * (k % 2)) + (float) Math.sin(ph) * size * 0.1f;
                float lift = Math.max(0, (float) Math.cos(ph)) * size * 0.1f;
                float fy = footY + up * lift;
                float kneeX = (hipX + footX) / 2 + side * size * 0.12f;
                float kneeY = hipY + up * size * 0.12f;
                b.line(hipX, hipY, kneeX, kneeY, size * 0.1f);
                b.line(kneeX, kneeY, footX, fy, size * 0.08f);
            }
        }
        b.setColor(c1, alpha);
        b.drawCentered(b.atlas.get(base + "_p"), cx, bodyY, bw, bh, 0, flipX, flipY);
        b.setColor(c2, alpha);
        b.drawCentered(b.atlas.get(base + "_s"), cx, bodyY, bw, bh, 0, flipX, flipY);
        b.setColor(0xffffffff, alpha);
        b.drawCentered(b.atlas.get(base + "_o"), cx, bodyY, bw, bh, 0, flipX, flipY);
    }

    /** Draws a player in world space with interpolation. */
    public void draw(Batch b, Player p, float interp, Fx fx, float dt, boolean twoColors) {
        float x = p.px + (p.x - p.px) * interp;
        float y = p.py + (p.y - p.py) * interp;
        float rot = p.prot + (p.rot - p.prot) * interp;
        float s = p.size();
        int c1 = p.isSecond && twoColors ? color2 : color1;
        int c2 = p.isSecond && twoColors ? color1 : color2;
        boolean flipX = p.facingLeft;
        boolean flipY = p.flipped && p.mode != Objs.CUBE && p.mode != Objs.BALL;
        int which = p.isSecond ? 1 : 0;
        if (p.mode == Objs.WAVE) {
            drawWaveTrail(b, which, x, y, c1, s * 0.35f);
        }
        float anim = p.grounded ? p.animT : 0.25f;
        drawIcon(b, p.mode, icon[p.mode], x, y, s, rot, flipX, flipY, c1, c2, glowOn, 1f, anim);
        // exhaust particles
        if (fx != null && (p.mode == Objs.SHIP || p.mode == Objs.UFO || p.mode == Objs.SWING) && !p.dead) {
            particleTimer += dt;
            while (particleTimer > 0.016f) {
                particleTimer -= 0.016f;
                float back = (p.facingLeft ? 1 : -1) * s * 0.6f;
                fx.spawn(Fx.K_SQUARE, x + back, y - p.up() * s * 0.15f, -p.vx * 0.3f + fx.rnd(-1, 1), fx.rnd(-1, 1),
                        fx.rnd(0.2f, 0.4f), s * fx.rnd(0.12f, 0.22f), 0, p.holding ? c2 : c1, true, 0, 2f);
            }
        }
    }
}
