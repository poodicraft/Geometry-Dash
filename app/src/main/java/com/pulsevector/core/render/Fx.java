package com.pulsevector.core.render;

import com.pulsevector.core.gfx.Batch;
import com.pulsevector.core.gfx.Col;
import com.pulsevector.core.gfx.Region;
import com.pulsevector.core.gfx.RenderBackend;

/** Pooled particle and ring effects in world space. */
public final class Fx {
    private static final int MAX = 1600;
    private final float[] x = new float[MAX], y = new float[MAX], vx = new float[MAX], vy = new float[MAX];
    private final float[] life = new float[MAX], maxLife = new float[MAX], s0 = new float[MAX], s1 = new float[MAX];
    private final float[] rot = new float[MAX], vrot = new float[MAX], grav = new float[MAX], drag = new float[MAX];
    private final int[] color = new int[MAX], kind = new int[MAX];
    private final boolean[] add = new boolean[MAX];
    private int count;

    private static final int RMAX = 64;
    private final float[] rx = new float[RMAX], ry = new float[RMAX], rr0 = new float[RMAX], rr1 = new float[RMAX];
    private final float[] rlife = new float[RMAX], rmax = new float[RMAX];
    private final int[] rcol = new int[RMAX];
    private int rcount;

    public static final int K_SQUARE = 0, K_DOT = 1, K_SPARK = 2, K_TRI = 3, K_GLOW = 4, K_DIAMOND = 5;
    private Region[] regions;
    private Region ring;
    private long seed = 12345;
    public float quality = 1f;

    public void init(Batch b) {
        regions = new Region[]{b.atlas.get("p_square"), b.atlas.get("p_dot"), b.atlas.get("p_spark"),
                b.atlas.get("p_tri"), b.atlas.get("glow"), b.atlas.get("p_diamond")};
        ring = b.atlas.get("ring");
    }

    public float rnd() {
        seed = seed * 6364136223846793005L + 1442695040888963407L;
        return ((seed >>> 40) & 0xffffff) / (float) 0x1000000;
    }

    public float rnd(float a, float b) { return a + (b - a) * rnd(); }

    public void clear() {
        count = 0;
        rcount = 0;
    }

    public void spawn(int k, float px, float py, float pvx, float pvy, float lifeS, float size0, float size1, int col,
                      boolean additive, float g, float dr) {
        if (count >= MAX) return;
        int i = count++;
        kind[i] = k; x[i] = px; y[i] = py; vx[i] = pvx; vy[i] = pvy; life[i] = lifeS; maxLife[i] = lifeS;
        s0[i] = size0; s1[i] = size1; color[i] = col; add[i] = additive; grav[i] = g; drag[i] = dr;
        rot[i] = rnd(0, 360); vrot[i] = rnd(-360, 360);
    }

    public void ring(float px, float py, float r0, float r1, float lifeS, int col) {
        if (rcount >= RMAX) return;
        int i = rcount++;
        rx[i] = px; ry[i] = py; rr0[i] = r0; rr1[i] = r1; rlife[i] = lifeS; rmax[i] = lifeS; rcol[i] = col;
    }

    private int n(int base) { return Math.max(1, (int) (base * quality)); }

    // ---- effects ----
    public void explosion(float px, float py, int c1, int c2) {
        for (int i = 0, m = n(36); i < m; i++) {
            float a = rnd(0, 6.283f), sp = rnd(2, 13);
            spawn(K_SQUARE, px, py, (float) Math.cos(a) * sp, (float) Math.sin(a) * sp, rnd(0.4f, 0.9f), rnd(0.15f, 0.4f), 0.02f,
                    i % 2 == 0 ? c1 : c2, true, -6f, 1.5f);
        }
        for (int i = 0, m = n(14); i < m; i++) {
            float a = rnd(0, 6.283f), sp = rnd(6, 20);
            spawn(K_SPARK, px, py, (float) Math.cos(a) * sp, (float) Math.sin(a) * sp, rnd(0.2f, 0.45f), 0.5f, 0.1f, 0xffffffff, true, 0, 3f);
        }
        ring(px, py, 0.2f, 3.2f, 0.45f, c1);
        ring(px, py, 0.1f, 2f, 0.3f, 0xffffffff);
        spawn(K_GLOW, px, py, 0, 0, 0.35f, 5f, 1f, c1, true, 0, 0);
    }

    public void burst(float px, float py, int col, int amount, float speed) {
        for (int i = 0, m = n(amount); i < m; i++) {
            float a = rnd(0, 6.283f), sp = rnd(speed * 0.3f, speed);
            spawn(K_DOT, px, py, (float) Math.cos(a) * sp, (float) Math.sin(a) * sp, rnd(0.25f, 0.6f), rnd(0.12f, 0.3f), 0f, col, true, 0, 2.5f);
        }
    }

    public void orbHit(float px, float py, int col) {
        ring(px, py, 0.5f, 1.6f, 0.3f, col);
        burst(px, py, col, 8, 4f);
    }

    public void dust(float px, float py, float up, int col) {
        for (int i = 0, m = n(5); i < m; i++) {
            spawn(K_SQUARE, px + rnd(-0.3f, 0.3f), py, rnd(-3f, -0.5f), up * rnd(0.5f, 2.5f), rnd(0.2f, 0.4f), rnd(0.08f, 0.16f), 0, col, true, 0, 2f);
        }
    }

    public void coin(float px, float py) {
        ring(px, py, 0.4f, 2.4f, 0.5f, 0xffffd65a);
        for (int i = 0, m = n(16); i < m; i++) {
            float a = rnd(0, 6.283f), sp = rnd(2, 7);
            spawn(K_DIAMOND, px, py, (float) Math.cos(a) * sp, (float) Math.sin(a) * sp, rnd(0.4f, 0.8f), 0.3f, 0f, 0xffffe08a, true, -4f, 1.5f);
        }
    }

    public void streak(float px, float y0, float y1, int col) {
        float lo = Math.min(y0, y1), hi = Math.max(y0, y1);
        int steps = (int) Math.min(30, (hi - lo) * 2) + 1;
        for (int i = 0; i < steps; i++) {
            float yy = lo + (hi - lo) * i / (float) steps;
            spawn(K_DOT, px + rnd(-0.15f, 0.15f), yy, rnd(-1, 1), 0, rnd(0.15f, 0.35f), 0.35f, 0f, col, true, 0, 1f);
        }
    }

    public void fireworks(float px, float py) {
        int[] cols = {0xffff5ad7, 0xff3ae8ff, 0xffffd23a, 0xff4cff6a, 0xffffffff};
        for (int k = 0; k < 5; k++) {
            float cx = px + rnd(-6, 6), cy = py + rnd(-1, 4);
            int c = cols[k % cols.length];
            ring(cx, cy, 0.2f, 2.5f, 0.6f, c);
            for (int i = 0, m = n(20); i < m; i++) {
                float a = rnd(0, 6.283f), sp = rnd(3, 9);
                spawn(K_DOT, cx, cy, (float) Math.cos(a) * sp, (float) Math.sin(a) * sp, rnd(0.6f, 1.2f), 0.25f, 0f, c, true, -5f, 1f);
            }
        }
    }

    public void update(float dt) {
        for (int i = 0; i < count; i++) {
            life[i] -= dt;
            if (life[i] <= 0) {
                count--;
                copy(count, i);
                i--;
                continue;
            }
            float dr = 1f / (1f + drag[i] * dt);
            vx[i] *= dr;
            vy[i] = vy[i] * dr + grav[i] * dt;
            x[i] += vx[i] * dt;
            y[i] += vy[i] * dt;
            rot[i] += vrot[i] * dt;
        }
        for (int i = 0; i < rcount; i++) {
            rlife[i] -= dt;
            if (rlife[i] <= 0) {
                rcount--;
                rx[i] = rx[rcount]; ry[i] = ry[rcount]; rr0[i] = rr0[rcount]; rr1[i] = rr1[rcount];
                rlife[i] = rlife[rcount]; rmax[i] = rmax[rcount]; rcol[i] = rcol[rcount];
                i--;
            }
        }
    }

    private void copy(int from, int to) {
        x[to] = x[from]; y[to] = y[from]; vx[to] = vx[from]; vy[to] = vy[from]; life[to] = life[from];
        maxLife[to] = maxLife[from]; s0[to] = s0[from]; s1[to] = s1[from]; rot[to] = rot[from]; vrot[to] = vrot[from];
        grav[to] = grav[from]; drag[to] = drag[from]; color[to] = color[from]; kind[to] = kind[from]; add[to] = add[from];
    }

    /** Draws in world space (camera transform already applied). */
    public void draw(Batch b) {
        b.setBlend(RenderBackend.BLEND_ADD);
        for (int i = 0; i < rcount; i++) {
            float t = 1 - rlife[i] / rmax[i];
            float r = rr0[i] + (rr1[i] - rr0[i]) * (1 - (1 - t) * (1 - t));
            b.setColor(rcol[i], (1 - t) * 0.9f);
            b.drawCentered(ring, rx[i], ry[i], r * 2, r * 2, 0);
        }
        for (int pass = 0; pass < 2; pass++) {
            b.setBlend(pass == 0 ? RenderBackend.BLEND_ADD : RenderBackend.BLEND_NORMAL);
            for (int i = 0; i < count; i++) {
                if (add[i] != (pass == 0)) continue;
                float t = 1 - life[i] / maxLife[i];
                float s = s0[i] + (s1[i] - s0[i]) * t;
                b.setColor(color[i], Math.min(1, (1 - t) * 1.5f));
                Region r = regions[kind[i]];
                if (kind[i] == K_SPARK) {
                    float ang = (float) Math.toDegrees(Math.atan2(vy[i], vx[i]));
                    b.drawCentered(r, x[i], y[i], s * 2.5f, s * 0.5f, -ang);
                } else {
                    b.drawCentered(r, x[i], y[i], s, s, kind[i] == K_GLOW ? 0 : rot[i]);
                }
            }
        }
        b.setBlend(RenderBackend.BLEND_NORMAL);
        b.setColor(Col.WHITE, 1f);
    }

    public int count() { return count; }
}
