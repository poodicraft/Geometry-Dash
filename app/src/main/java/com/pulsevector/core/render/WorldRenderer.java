package com.pulsevector.core.render;

import com.pulsevector.core.game.Channels;
import com.pulsevector.core.game.LevelObject;
import com.pulsevector.core.game.ObjDef;
import com.pulsevector.core.game.Objs;
import com.pulsevector.core.game.World;
import com.pulsevector.core.gfx.Batch;
import com.pulsevector.core.gfx.Col;
import com.pulsevector.core.gfx.Font;
import com.pulsevector.core.gfx.Region;
import com.pulsevector.core.gfx.RenderBackend;

/** Draws level objects of a running world (also used by the editor with editor flags). */
public final class WorldRenderer {
    private Region[][] layerRegions;
    private Region glow, white, ring;
    public float glowAmount = 1f;
    public boolean editorMode;
    public boolean showHitboxes;
    /** Bitmask of coins already collected in previous runs (drawn as ghosts). */
    public int savedCoins;

    public void init(Batch b) {
        layerRegions = new Region[Objs.BY_ID.length][];
        for (ObjDef d : Objs.ALL) {
            Region[] r = new Region[d.layers.length];
            for (int i = 0; i < r.length; i++) r[i] = b.atlas.get(d.layers[i]);
            layerRegions[d.id] = r;
        }
        glow = b.atlas.get("glow");
        white = b.atlas.white();
        ring = b.atlas.get("ring");
    }

    public static int darkFill(int main, int bg) {
        int d = Col.mul(main, 0.13f);
        return Col.lerp(d, Col.mul(bg, 0.5f), 0.35f);
    }

    /**
     * @param pulse music pulse 0..1 for orb/portal throbbing.
     */
    public void draw(Batch b, World w, Camera cam, float time, float pulse) {
        w.computeRenderColors();
        float left = cam.left(), right = cam.right();
        float bottom = cam.bottom() - 2, top = cam.top() + 2;
        int bg = w.chRender[Channels.BG];
        // pass 0: glows (additive); pass 1: normal layers
        for (int pass = 0; pass < 2; pass++) {
            b.setBlend(pass == 0 ? RenderBackend.BLEND_ADD : RenderBackend.BLEND_NORMAL);
            int[] order = w.drawOrder;
            for (int k = 0; k < order.length; k++) {
                int i = order[k];
                float x = w.ox[i], y = w.oy[i];
                float e = w.extent[i];
                if (x + e < left || x - e > right || y + e < bottom || y - e > top) continue;
                ObjDef d = w.def[i];
                if (d.kind == ObjDef.TRIGGER || d.kind == ObjDef.STARTPOS || d.kind == ObjDef.TEXT) continue;
                if (!w.enabled(i)) continue;
                float a = w.alpha(i);
                if (a <= 0.003f) continue;
                LevelObject o = w.obj[i];
                int main = w.chRender[clampCh(o.mainChannel())];
                int sec = w.chRender[clampCh(o.secondChannel())];
                // group pulses
                for (int g : o.groups) {
                    if (g > 0 && g < World.MAX_GROUP && w.gPulseAmt[g] > 0) {
                        main = Col.lerp(main, w.gPulseColor[g], w.gPulseAmt[g]);
                        sec = Col.lerp(sec, w.gPulseColor[g], w.gPulseAmt[g]);
                    }
                }
                float sc = 1f;
                float extraRot = 0;
                if (d.kind == ObjDef.ORB) sc = 1f + 0.12f * pulse;
                if (d.kind == ObjDef.COIN) {
                    if ((w.used[i] & 3) != 0) continue;
                    if (w.coinNum[i] >= 0 && (savedCoins & (1 << w.coinNum[i])) != 0) a *= 0.35f;
                    extraRot = 0;
                    sc = 1f + 0.06f * (float) Math.sin(time * 4);
                }
                drawObj(b, d, o, x, y, w.orot[i] + extraRot, sc, main, sec, bg, a, pass, time);
            }
        }
        b.setBlend(RenderBackend.BLEND_NORMAL);
        if (showHitboxes) drawHitboxes(b, w, left, right);
        w.clearGroupPulses();
    }

    private static int clampCh(int c) {
        return c <= 0 || c >= Channels.COUNT ? Channels.BLOCK : c;
    }

    public void drawObj(Batch b, ObjDef d, LevelObject o, float x, float y, float rot, float extraScale, int main, int sec,
                        int bg, float alpha, int pass, float time) {
        Region[] regs = layerRegions[d.id];
        float s = o.scale * extraScale;
        float w = d.w * s, h = d.h * s;
        for (int l = 0; l < regs.length; l++) {
            boolean add = d.layerAdd[l];
            if (add != (pass == 0)) continue;
            int c;
            switch (d.layerColor[l]) {
                case ObjDef.C_MAIN: c = main; break;
                case ObjDef.C_DARK: c = darkFill(main, bg); break;
                case ObjDef.C_SEC: c = sec; break;
                case ObjDef.C_FIXED: c = d.layerFixed[l]; break;
                case ObjDef.C_BG_DARK: c = Col.mul(bg, 0.3f); break;
                default: c = 0xffffffff; break;
            }
            float la = alpha;
            float lw = w, lh = h;
            if (add) {
                la *= glowAmount * (d.kind == ObjDef.SOLID || d.kind == ObjDef.SLOPE ? 0.55f : 0.8f);
                String ln = d.layers[l];
                if (ln.equals("glow")) { lw = w * 2.2f; lh = h * 2.2f; }
                else if (ln.endsWith("_g")) { lw = w * 1.5f; lh = h * 1.5f; }
            }
            float r = rot;
            if (d.layerSpin[l]) r += time * (d.kind == ObjDef.ORB ? 90f : 260f);
            b.setColor(c, la * (Col.a(c) / 255f));
            b.drawCentered(regs[l], x, y, lw, lh, r, o.flipX, o.flipY);
        }
    }

    private void drawHitboxes(Batch b, World w, float left, float right) {
        for (int i = 0; i < w.n; i++) {
            float x = w.ox[i];
            if (x < left - 3 || x > right + 3) continue;
            ObjDef d = w.def[i];
            if (d.hbShape == ObjDef.HB_NONE || !w.enabled(i)) continue;
            int c = d.kind == ObjDef.HAZARD ? 0xffff3030 : (d.kind == ObjDef.SOLID || d.kind == ObjDef.SLOPE ? 0xff3060ff : 0xff30ff60);
            b.setColor(c, 0.8f);
            LevelObject o = w.obj[i];
            if (d.hbShape == ObjDef.HB_CIRCLE) {
                float r = d.radius * Math.abs(o.scale);
                b.setBlend(RenderBackend.BLEND_ADD);
                b.drawCentered(ring, x, w.oy[i], r * 2.3f, r * 2.3f, 0);
                b.setBlend(RenderBackend.BLEND_NORMAL);
            } else {
                b.push();
                b.translate(x, w.oy[i]);
                b.rotate(-w.orot[i]);
                float hx = d.hbx * o.scale * (o.flipX ? -1 : 1), hy = d.hby * o.scale * (o.flipY ? -1 : 1);
                float hw = d.hbw * o.scale, hh = d.hbh * o.scale;
                b.rectOutline(hx - hw / 2, hy - hh / 2, hw, hh, 0.04f);
                b.pop();
            }
        }
    }

    /** Draws text objects in screen space (y down) after the world pass. */
    public void drawTexts(Batch b, Font f, World w, Camera cam, float uiScale) {
        for (int i = 0; i < w.n; i++) {
            if (w.def[i].kind != ObjDef.TEXT || !w.enabled(i)) continue;
            float x = w.ox[i];
            if (x < cam.left() - 10 || x > cam.right() + 10) continue;
            LevelObject o = w.obj[i];
            float a = w.alpha(i);
            int c = w.chRender[clampCh(o.mainChannel())];
            float size = cam.scale * 0.8f * o.scale;
            float sx = cam.toScreenX(x), sy = cam.toScreenY(w.oy[i]) - size * 0.55f;
            b.setColor(Col.withAlpha(c, a), 1f);
            f.drawOutlined(b, o.text, sx, sy, size, Font.CENTER, Col.withAlpha(c, a), Col.withAlpha(0xff000000, a * 0.8f));
        }
    }
}
