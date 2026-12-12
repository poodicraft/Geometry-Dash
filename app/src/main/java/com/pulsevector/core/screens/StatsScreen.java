package com.pulsevector.core.screens;

import com.pulsevector.core.Game;
import com.pulsevector.core.Screen;
import com.pulsevector.core.audio.Sfx;
import com.pulsevector.core.game.Level;
import com.pulsevector.core.gfx.Font;
import com.pulsevector.core.save.Progress;
import com.pulsevector.core.ui.Ui;

/** Player statistics. */
public final class StatsScreen extends Screen {
    public StatsScreen(Game g) { super(g); }

    @Override
    public void back() { g.sfx(Sfx.BACK); g.setScreen(new MainMenuScreen(g)); }

    @Override
    public void frame(float dt) {
        float W = ui.W;
        if (ui.button("back", 20, 16, 90, 90, null, "ic_back", Ui.ACCENT)) back();
        ui.textGlow("STATISTICS", W / 2, 30, 50, Ui.ACCENT, Font.CENTER);
        Progress p = g.progress;
        int secs = p.stat(Progress.S_TIME);
        String[][] rows = {
                {"Total jumps", "" + p.stat(Progress.S_JUMPS)},
                {"Total attempts", "" + p.stat(Progress.S_ATTEMPTS)},
                {"Crashes", "" + p.stat(Progress.S_DEATHS)},
                {"Levels completed", p.completedOfficial() + " / " + p.totalLevels},
                {"Practice completions", "" + p.stat(Progress.S_PRACTICE)},
                {"Stars", "" + p.stars()},
                {"Secret coins", p.coins() + " / " + p.totalCoins},
                {"Orbs used", "" + p.stat(Progress.S_ORBS)},
                {"Pads used", "" + p.stat(Progress.S_PADS)},
                {"Portals entered", "" + p.stat(Progress.S_PORTALS)},
                {"Distance travelled", p.stat(Progress.S_DISTANCE) + " blocks"},
                {"Play time", (secs / 3600) + "h " + (secs / 60 % 60) + "m " + (secs % 60) + "s"},
                {"Practice checkpoints", "" + p.stat(Progress.S_CHECKPOINTS)},
                {"Levels created", "" + p.stat(Progress.S_CREATED)},
                {"Objects placed", "" + p.stat(Progress.S_PLACED)},
                {"Editor playtests", "" + p.stat(Progress.S_PLAYTESTS)},
                {"Custom levels beaten", "" + p.stat(Progress.S_CUSTOM_DONE)},
                {"Achievements", p.achievedCount() + " / " + Progress.ACH.size()},
        };
        float x = 140, y0 = 120, w = W - 280, h = Ui.H - 140;
        float rowH = 58;
        int levelRows = g.library.official.size();
        float content = (rows.length + levelRows + 2) * rowH;
        float off = ui.beginScroll("stats", x, y0, w, h, content);
        float y = y0 - off;
        for (String[] r : rows) {
            if (y > y0 - rowH && y < Ui.H) {
                ui.panel(x, y, w, rowH - 8, 0xd0101830, 0, 16);
                ui.text(r[0], x + 24, y + 10, 28, Ui.DIM, Font.LEFT);
                ui.text(r[1], x + w - 24, y + 10, 28, 0xffffffff, Font.RIGHT);
            }
            y += rowH;
        }
        y += rowH * 0.5f;
        if (y > y0 - rowH && y < Ui.H) ui.text("Level progress", x, y, 32, Ui.ACCENT, Font.LEFT);
        y += rowH;
        for (Level l : g.library.official) {
            if (y > y0 - rowH && y < Ui.H) {
                ui.panel(x, y, w, rowH - 8, 0xd0101830, 0, 16);
                ui.text(l.name, x + 24, y + 10, 26, 0xffffffff, Font.LEFT);
                String s = g.save.completed(l.key) ? "Complete" : g.save.best(l.key) + "%";
                ui.text(s + "  |  " + g.save.attempts(l.key) + " attempts  |  " + g.save.jumps(l.key) + " jumps", x + w - 24, y + 12, 22, Ui.DIM, Font.RIGHT);
            }
            y += rowH;
        }
        ui.endScroll();
    }
}
