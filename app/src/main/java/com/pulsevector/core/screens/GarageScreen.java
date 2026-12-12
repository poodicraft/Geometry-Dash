package com.pulsevector.core.screens;

import com.pulsevector.core.Game;
import com.pulsevector.core.Screen;
import com.pulsevector.core.audio.Sfx;
import com.pulsevector.core.game.Objs;
import com.pulsevector.core.gfx.Font;
import com.pulsevector.core.save.Progress;
import com.pulsevector.core.ui.Ui;

/** Icon and color customization. */
public final class GarageScreen extends Screen {
    private int mode;
    private String message;
    private float messageT;
    private int colorSlot; // 0 primary, 1 secondary
    private float t;

    public GarageScreen(Game g) {
        super(g);
    }

    @Override
    public void back() {
        g.sfx(Sfx.BACK);
        g.save.save();
        g.setScreen(new MainMenuScreen(g));
    }

    @Override
    public void frame(float dt) {
        t += dt;
        float W = ui.W;
        Progress p = g.progress;
        if (ui.button("back", 20, 16, 90, 90, null, "ic_back", Ui.ACCENT)) back();
        ui.textGlow("GARAGE", W / 2, 30, 50, Ui.ACCENT2, Font.CENTER);

        // preview
        float pvx = 210, pvy = 250;
        ui.panel(40, 130, 340, 300, 0xd00a1024, Ui.ACCENT2, 30);
        int icon = p.selectedIcon(mode);
        float rot = mode == Objs.BALL ? t * 120 : 0;
        g.playerRenderer.drawIcon(ui.b, mode, icon, pvx, pvy, 130, rot, false, false, g.playerRenderer.color1,
                g.playerRenderer.color2, p.glow(), 1f, t * 1.5f);
        ui.text(Objs.MODE_NAMES[mode] + " #" + (icon + 1), pvx, 360, 28, 0xffffffff, Font.CENTER);
        if (ui.toggle("glow", 70, 386, 280, 40, "Glow", p.glow())) {
            g.save.setB("glow", !p.glow());
            g.loadIconSelection();
        }

        // mode tabs
        float tabW = Math.min(110, (W - 460) / 8f);
        for (int m = 0; m < 8; m++) {
            float tx = 420 + m * tabW;
            boolean sel = m == mode;
            ui.panel(tx + 4, 124, tabW - 8, 90, sel ? 0xff1c2a50 : 0xc0101830, sel ? Objs.MODE_COLORS[m] : 0xff3a4462, 20);
            g.playerRenderer.drawIcon(ui.b, m, p.selectedIcon(m), tx + tabW / 2, 169, 46, 0, false, false,
                    g.playerRenderer.color1, g.playerRenderer.color2, false, 1f, 0);
            if (ui.click("tab" + m, tx, 124, tabW, 90)) { mode = m; g.sfx(Sfx.CLICK); }
        }
        // icon grid
        int count = Progress.ICON_COUNT[mode];
        float gx = 420, gy = 228, cell = Math.min(100, (W - 460) / 8f);
        for (int i = 0; i < count; i++) {
            float cx = gx + (i % 8) * cell, cy = gy + (i / 8) * cell;
            boolean unlocked = p.isIconUnlocked(mode, i);
            boolean sel = i == icon;
            ui.panel(cx + 4, cy + 4, cell - 8, cell - 8, sel ? 0xff22325c : 0xc0101830, sel ? Ui.WARN : 0xff2a3452, 18);
            if (unlocked) {
                g.playerRenderer.drawIcon(ui.b, mode, i, cx + cell / 2, cy + cell / 2, cell * 0.5f, 0, false, false,
                        g.playerRenderer.color1, g.playerRenderer.color2, false, 1f, 0);
            } else {
                g.playerRenderer.drawIcon(ui.b, mode, i, cx + cell / 2, cy + cell / 2, cell * 0.5f, 0, false, false,
                        0xff303848, 0xff252c3a, false, 1f, 0);
                ui.icon("ic_lock", cx + cell / 2, cy + cell / 2, cell * 0.4f, 0xffaab0c0);
            }
            if (ui.click("ic" + i, cx, cy, cell, cell)) {
                if (unlocked) {
                    p.setSelectedIcon(mode, i);
                    g.loadIconSelection();
                    g.sfx(Sfx.CLICK);
                } else {
                    message = p.iconRequirement(mode, i);
                    messageT = 2.5f;
                    g.sfx(Sfx.BACK);
                }
            }
        }
        // colors
        float cy0 = 470;
        ui.panel(40, cy0 - 14, W - 80, 236, 0xc00a1024, 0xff3a4462, 26);
        String[] slots = {"Primary", "Secondary"};
        for (int s = 0; s < 2; s++) {
            boolean sel = colorSlot == s;
            if (ui.button("slot" + s, 60, cy0 + s * 100, 200, 84, slots[s], null, sel ? Ui.ACCENT : 0xff4a5472)) {
                colorSlot = s;
                g.sfx(Sfx.CLICK);
            }
            int c = s == 0 ? p.color1() : p.color2();
            ui.b.setColor(c, 1f);
            ui.b.drawCentered(ui.b.atlas.get("circle"), 290, cy0 + s * 100 + 42, 40, 40, 0);
        }
        float pal = 320;
        float csz = Math.min(64, (W - pal - 80) / 12f);
        for (int i = 0; i < Progress.PALETTE.length; i++) {
            float x = pal + (i % 12) * csz, y = cy0 + 10 + (i / 12) * (csz + 16);
            boolean unlocked = p.isColorUnlocked(i);
            int selIdx = colorSlot == 0 ? p.color1Index() : p.color2Index();
            ui.b.setColor(Progress.PALETTE[i], unlocked ? 1f : 0.25f);
            ui.b.drawCentered(ui.b.atlas.get("circle"), x + csz / 2, y + csz / 2, csz * 0.78f, csz * 0.78f, 0);
            if (i == selIdx) {
                ui.b.setColor(0xffffffff, 1f);
                ui.b.drawCentered(ui.b.atlas.get("ring_thick"), x + csz / 2, y + csz / 2, csz * 0.98f, csz * 0.98f, 0);
            }
            if (!unlocked) ui.icon("ic_lock", x + csz / 2, y + csz / 2, csz * 0.4f, 0xffffffff);
            if (ui.click("col" + i, x, y, csz, csz)) {
                if (unlocked) {
                    g.save.setI(colorSlot == 0 ? "color1" : "color2", i);
                    g.loadIconSelection();
                    g.sfx(Sfx.CLICK);
                } else {
                    message = p.colorRequirement(i);
                    messageT = 2.5f;
                    g.sfx(Sfx.BACK);
                }
            }
        }
        ui.text("Setting the " + (colorSlot == 0 ? "PRIMARY" : "SECONDARY") + " colour - earn stars to unlock more",
                pal + 220, cy0 + 2 * (csz + 16) + 32, 20, Ui.DIM, Font.LEFT);
        if (ui.button("swap", pal, cy0 + 2 * (csz + 16) + 14, 200, 60, "Swap", null, Ui.ACCENT2)) {
            int a = p.color1Index(), b = p.color2Index();
            g.save.setI("color1", b);
            g.save.setI("color2", a);
            g.loadIconSelection();
            g.sfx(Sfx.CLICK);
        }
        if (message != null && messageT > 0) {
            messageT -= dt;
            float w = g.font.width(message, 30) + 80;
            ui.panel(W / 2 - w / 2, Ui.H - 110, w, 70, 0xf0201028, Ui.WARN, 20);
            ui.text(message, W / 2, Ui.H - 92, 30, 0xffffffff, Font.CENTER);
        }
    }
}
