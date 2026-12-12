package com.pulsevector.core.render;

import com.pulsevector.core.game.Player;
import com.pulsevector.core.game.World;
import com.pulsevector.core.gfx.Batch;

/** Smooth-following game camera with mirror flip and shake. */
public final class Camera {
    public float x, y;
    public float viewH = 11f, viewW = 20f;
    public float scale = 60f;
    public float mirror;       // 0 normal .. 1 mirrored (animated)
    public float shake;
    public float zoom = 1f;
    private float shakeX, shakeY;
    private float dirOffset = 1f;
    private int screenW, screenH;
    private long seed = 1;

    public void setScreen(int w, int h) {
        screenW = w;
        screenH = h;
        scale = h / (viewH * zoom);
        viewW = w / scale;
    }

    public int screenW() { return screenW; }
    public int screenH() { return screenH; }

    /** Instantly centers on the world's player. */
    public void snap(World w) {
        Player p = w.p1;
        dirOffset = p.dir;
        x = targetX(w, p.x);
        y = targetY(w, p.y, true);
        mirror = w.mirror ? 1 : 0;
    }

    private float targetX(World w, float px) {
        if (w.level.platformer) return px + dirOffset * viewW * 0.08f;
        float tx = px + dirOffset * viewW * 0.17f;
        if (!w.hasEndGate) {
            float stop = w.endX - viewW * 0.5f + viewW * 0.12f;
            if (dirOffset > 0 && tx > stop) tx = stop;
        }
        return tx;
    }

    private float targetY(World w, float py, boolean instant) {
        if (w.level.platformer) return py + 1.2f;
        if (w.bounded) return (w.floorY + w.ceilY) * 0.5f;
        float bottom = y - viewH / 2f, top = y + viewH / 2f;
        if (instant) {
            bottom = w.floorY - 2.4f;
            top = bottom + viewH;
        }
        float minBottom = w.floorY - 2.4f;
        float nb = bottom;
        if (py - 2.8f < nb) nb = py - 2.8f;
        if (py + 3.6f > nb + viewH) nb = py + 3.6f - viewH;
        if (nb < minBottom) nb = minBottom;
        return nb + viewH / 2f;
    }

    public void update(World w, float interp, float dt) {
        Player p = w.p1;
        float px = p.px + (p.x - p.px) * interp;
        float py = p.py + (p.y - p.py) * interp;
        float d = w.level.platformer ? (p.facingLeft ? -1 : 1) : p.dir;
        dirOffset += (d - dirOffset) * Math.min(1, dt * 3f);
        float tx = targetX(w, px);
        if (w.level.platformer) x += (tx - x) * Math.min(1, dt * 6f);
        else x = tx;
        float ty = targetY(w, py, false);
        if (w.dual && w.p2 != null && !w.bounded) ty = Math.max(ty, (w.p1.y + w.p2.y) / 2f);
        float k = w.bounded ? 5f : 4f;
        if (w.level.platformer) k = 7f;
        y += (ty - y) * Math.min(1, dt * k);
        float mt = w.mirror ? 1 : 0;
        mirror += (mt - mirror) * Math.min(1, dt * 4f);
        if (Math.abs(mirror - mt) < 0.001f) mirror = mt;
        updateShake(dt);
    }

    public void updateShake(float dt) {
        if (shake > 0) {
            seed = seed * 6364136223846793005L + 1;
            float r1 = ((seed >>> 33) & 0xffff) / 65535f - .5f;
            seed = seed * 6364136223846793005L + 1;
            float r2 = ((seed >>> 33) & 0xffff) / 65535f - .5f;
            shakeX = r1 * shake * 0.6f;
            shakeY = r2 * shake * 0.6f;
            shake = Math.max(0, shake - dt * 2.2f);
        } else {
            shakeX = shakeY = 0;
        }
    }

    public float mirrorFactor() {
        return (float) Math.cos(Math.PI * mirror);
    }

    /** Sets the batch transform for world rendering (y up, blocks). */
    public void apply(Batch b) {
        float m = mirrorFactor();
        if (Math.abs(m) < 0.02f) m = m < 0 ? -0.02f : 0.02f;
        float cx = x + shakeX, cy = y + shakeY;
        b.setTransform(scale * m, 0, 0, scale, screenW / 2f - cx * scale * m, screenH / 2f - cy * scale, false);
    }

    public float left() { return x - viewW / 2f - 1f; }
    public float right() { return x + viewW / 2f + 1f; }
    public float bottom() { return y - viewH / 2f; }
    public float top() { return y + viewH / 2f; }

    /** World to screen pixel (y down) conversion. */
    public float toScreenX(float wx) { return screenW / 2f + (wx - x - shakeX) * scale * mirrorFactor(); }
    public float toScreenY(float wy) { return screenH / 2f - (wy - y - shakeY) * scale; }
    public float toWorldX(float sx) { return x + (sx - screenW / 2f) / scale / mirrorFactor(); }
    public float toWorldY(float sy) { return y - (sy - screenH / 2f) / scale; }
}
