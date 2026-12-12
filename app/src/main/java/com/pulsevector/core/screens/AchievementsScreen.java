package com.pulsevector.core.screens;

import com.pulsevector.core.Game;
import com.pulsevector.core.Screen;
import com.pulsevector.core.audio.Sfx;
import com.pulsevector.core.gfx.Font;
import com.pulsevector.core.save.Progress;
import com.pulsevector.core.ui.Ui;

/** Scrollable achievement list with progress. */
public final class AchievementsScreen extends Screen {
    public AchievementsScreen(Game g) { super(g); }

    @Override
    public void back() { g.sfx(Sfx.BACK); g.setScreen(new MainMenuScreen(g)); }

    @Override
    public void frame(float dt) {
        float W = ui.W;
        if (ui.button("back", 20, 16, 90, 90, null, "ic_back", Ui.ACCENT)) back();
        Progress p = g.progress;
        ui.textGlow("ACHIEVEMENTS  " + p.achievedCount() + "/" + Progress.ACH.size(), W / 2, 30, 46, Ui.WARN, Font.CENTER);
        float x = 140, y0 = 120, w = W - 280, h = Ui.H - 140;
        float rowH = 104;
        float off = ui.beginScroll("ach", x, y0, w, h, Progress.ACH.size() * rowH);
        for (int i = 0; i < Progress.ACH.size(); i++) {
            float y = y0 + i * rowH - off;
            if (y > Ui.H || y + rowH < y0 - 10) continue;
            Progress.Achievement a = Progress.ACH.get(i);
            boolean done = p.achieved(a);
            ui.panel(x, y, w, rowH - 12, done ? 0xe0142a1c : 0xe0101830, done ? Ui.GOOD : 0xff3a4462, 22);
            ui.icon("ic_trophy", x + 50, y + 46, 52, done ? Ui.WARN : 0xff505a70);
            ui.text(a.title, x + 100, y + 10, 30, 0xffffffff, Font.LEFT);
            ui.text(a.desc, x + 100, y + 50, 22, Ui.DIM, Font.LEFT);
            long v = Math.min(a.target, p.value(a));
            if (!done) {
                ui.progressBar(x + w - 330, y + 36, 210, 18, v / (float) a.target, Ui.ACCENT);
                ui.text(v + "/" + a.target, x + w - 24, y + 30, 22, Ui.DIM, Font.RIGHT);
            } else {
                ui.text("Reward: " + rewardName(a.reward), x + w - 24, y + 30, 22, Ui.GOOD, Font.RIGHT);
            }
        }
        ui.endScroll();
    }

    static String rewardName(String r) {
        int c = r.indexOf(':');
        String k = r.substring(0, c);
        int n = Integer.parseInt(r.substring(c + 1)) + 1;
        if (k.equals("color")) return "Color #" + n;
        return Character.toUpperCase(k.charAt(0)) + k.substring(1) + " #" + n;
    }
}
