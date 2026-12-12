package com.pulsevector.core.screens;

import com.pulsevector.core.Game;
import com.pulsevector.core.Screen;
import com.pulsevector.core.audio.Sfx;
import com.pulsevector.core.gfx.Font;
import com.pulsevector.core.save.SaveData;
import com.pulsevector.core.ui.Ui;

/** Audio, gameplay and display settings. */
public final class SettingsScreen extends Screen {
    private boolean confirmReset;

    public SettingsScreen(Game g) { super(g); }

    @Override
    public void back() {
        g.sfx(Sfx.BACK);
        g.save.save();
        g.setScreen(new MainMenuScreen(g));
    }

    private void toggleRow(String key, String label, boolean value, float x, float y, float w) {
        if (ui.toggle(key, x, y, w, 56, label, value)) {
            g.save.setB(key, !value);
            g.sfx(Sfx.CLICK);
        }
    }

    @Override
    public void frame(float dt) {
        float W = ui.W;
        SaveData s = g.save;
        if (ui.button("back", 20, 16, 90, 90, null, "ic_back", Ui.ACCENT)) back();
        ui.textGlow("SETTINGS", W / 2, 30, 50, Ui.ACCENT, Font.CENTER);
        float x = 140, y0 = 120, w = W - 280, h = Ui.H - 140;
        float off = ui.beginScroll("settings", x, y0, w, h, 1080);
        float y = y0 - off;
        float colW = (w - 60) / 2;
        ui.panel(x, y, w, 260, 0xd00a1024, 0xff3a4462, 24);
        float mv = ui.slider("music", x + 30, y + 20, colW, 80, "Music volume", s.musicVolume(), (int) (s.musicVolume() * 100) + "%");
        if (mv != s.musicVolume()) { s.setF("set.music", mv); g.applySettings(); }
        float sv = ui.slider("sfx", x + 30 + colW + 30, y + 20, colW - 30, 80, "SFX volume", s.sfxVolume(), (int) (s.sfxVolume() * 100) + "%");
        if (sv != s.sfxVolume()) { s.setF("set.sfx", sv); g.applySettings(); }
        if (!ui.sliderActive("sfx") && ui.released && sv != 0) { /* no-op */ }
        float offs = s.audioOffset();
        float nv = ui.slider("offset", x + 30, y + 130, w - 60, 80, "Music sync offset (tune if audio feels late/early)",
                (offs + 0.2f) / 0.4f, Math.round(offs * 1000) + " ms");
        float no = Math.round((nv * 0.4f - 0.2f) * 100) / 100f;
        if (no != offs) { s.setF("set.offset", no); g.applySettings(); }
        y += 280;
        ui.panel(x, y, w, 470, 0xd00a1024, 0xff3a4462, 24);
        float ry = y + 16;
        toggleRow("set.percent", "Show percentage", s.showPercent(), x + 30, ry, colW - 30);
        toggleRow("set.pbar", "Show progress bar", s.progressBar(), x + 60 + colW, ry, colW - 30);
        ry += 72;
        toggleRow("set.autocp", "Auto practice checkpoints", s.autoCheckpoints(), x + 30, ry, colW - 30);
        toggleRow("set.pmusic", "Level music in practice", s.practiceMusic(), x + 60 + colW, ry, colW - 30);
        ry += 72;
        toggleRow("set.shake", "Screen shake", s.screenShake(), x + 30, ry, colW - 30);
        toggleRow("set.flash", "Death flash", s.flashOnDeath(), x + 60 + colW, ry, colW - 30);
        ry += 72;
        toggleRow("set.vibrate", "Vibration", s.vibration(), x + 30, ry, colW - 30);
        toggleRow("set.fps", "Show FPS", s.showFps(), x + 60 + colW, ry, colW - 30);
        ry += 72;
        toggleRow("set.hitbox", "Show hitboxes", s.showHitboxes(), x + 30, ry, colW - 30);
        ry += 80;
        String[] q = {"Low", "Medium", "High"};
        ui.text("Particles", x + 30, ry + 14, 28, 0xffffffff, Font.LEFT);
        for (int i = 0; i < 3; i++) {
            if (ui.button("pq" + i, x + 260 + i * 170, ry, 150, 60, q[i], null, s.particleQuality() == i ? Ui.ACCENT : 0xff4a5472)) {
                s.setI("set.particles", i);
                g.sfx(Sfx.CLICK);
            }
        }
        y += 490;
        ui.panel(x, y, w, 290, 0xd00a1024, 0xff3a4462, 24);
        ui.text(Game.TITLE + " v" + Game.VERSION, x + 30, y + 20, 30, 0xffffffff, Font.LEFT);
        ui.text("An original neon rhythm runner for Android.", x + 30, y + 64, 22, Ui.DIM, Font.LEFT);
        ui.text("All levels, music, sound and art are original and generated for this game.", x + 30, y + 96, 22, Ui.DIM, Font.LEFT);
        ui.text("Font: Inter (SIL Open Font License).", x + 30, y + 128, 22, Ui.DIM, Font.LEFT);
        if (ui.button("reset", x + 30, y + 180, 360, 80, "Reset progress", "ic_trash", Ui.BAD)) {
            confirmReset = true;
            g.sfx(Sfx.CLICK);
        }
        ui.endScroll();
        if (confirmReset) {
            ui.consume();
            ui.dim(0.7f);
            float pw = 760, ph = 300, px = W / 2 - pw / 2, py = Ui.H / 2 - ph / 2;
            ui.panel(px, py, pw, ph, 0xf0101830, Ui.BAD, 28);
            ui.text("Delete all progress?", W / 2, py + 34, 40, 0xffffffff, Font.CENTER);
            ui.text("Stats, unlocks and settings will be erased.\nCustom levels are kept.", W / 2, py + 96, 24, Ui.DIM, Font.CENTER);
            if (ui.button("rs_yes", px + 50, py + 190, 300, 84, "Delete", null, Ui.BAD)) {
                s.clearAll();
                g.applySettings();
                g.loadIconSelection();
                confirmReset = false;
            }
            if (ui.button("rs_no", px + pw - 350, py + 190, 300, 84, "Cancel", null, Ui.GOOD)) confirmReset = false;
        }
    }
}
