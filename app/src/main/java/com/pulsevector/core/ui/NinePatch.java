package com.pulsevector.core.ui;

import com.pulsevector.core.gfx.Atlas;
import com.pulsevector.core.gfx.Batch;
import com.pulsevector.core.gfx.Region;

/** Scalable rounded panel drawn from 9 sub-regions of a square atlas region. */
public final class NinePatch {
    private final Region[] parts = new Region[9];
    private final float border;

    public NinePatch(Atlas atlas, String name, int borderPx) {
        Region r = atlas.get(name);
        border = borderPx;
        float du = (r.u1 - r.u0), dv = (r.v1 - r.v0);
        float bu = borderPx / (float) r.w * du, bv = borderPx / (float) r.h * dv;
        float[] us = {r.u0, r.u0 + bu, r.u1 - bu, r.u1};
        float[] vs = {r.v0, r.v0 + bv, r.v1 - bv, r.v1};
        for (int j = 0; j < 3; j++)
            for (int i = 0; i < 3; i++)
                parts[j * 3 + i] = new Region(name + i + j, r.page, us[i], vs[j], us[i + 1], vs[j + 1], 1, 1);
    }

    /** Draws in a y-down space; corner = on-screen corner size. */
    public void draw(Batch b, float x, float y, float w, float h, float corner) {
        float c = Math.min(corner, Math.min(w, h) / 2f);
        float[] xs = {x, x + c, x + w - c, x + w};
        float[] ys = {y, y + c, y + h - c, y + h};
        for (int j = 0; j < 3; j++)
            for (int i = 0; i < 3; i++) {
                float pw = xs[i + 1] - xs[i], ph = ys[j + 1] - ys[j];
                if (pw <= 0 || ph <= 0) continue;
                b.draw(parts[j * 3 + i], xs[i], ys[j], pw, ph);
            }
    }

    public float border() { return border; }
}
