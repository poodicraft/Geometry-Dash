package com.pulsevector.core.screens;

import com.pulsevector.core.Game;
import com.pulsevector.core.Screen;
import com.pulsevector.core.audio.Sfx;
import com.pulsevector.core.audio.Songs;
import com.pulsevector.core.game.Level;
import com.pulsevector.core.game.Objs;
import com.pulsevector.core.gfx.Col;
import com.pulsevector.core.gfx.Font;
import com.pulsevector.core.save.SaveData;
import com.pulsevector.core.ui.Ui;

/** Swipeable official level cards. */
public final class LevelSelectScreen extends Screen {
    private int page;
    private float pos;          // animated page position
    private float dragStartPos;
    private boolean dragging;

    public LevelSelectScreen(Game g, String focusKey) {
        super(g);
        if (focusKey != null) {
            for (int i = 0; i < g.library.official.size(); i++) if (g.library.official.get(i).key.equals(focusKey)) page = i;
        } else {
            page = g.save.getI("ui.lastPage", 0);
        }
        page = Math.max(0, Math.min(g.library.official.size() - 1, page));
        pos = page;
    }

    @Override
    public void show() { g.playMenuMusic(); }

    @Override
    public void back() { g.sfx(Sfx.BACK); g.setScreen(new MainMenuScreen(g)); }

    @Override
    public void frame(float dt) {
        float W = ui.W;
        int n = g.library.official.size();
        if (n == 0) {
            ui.text("No levels found", W / 2, 300, 40, 0xffffffff, Font.CENTER);
            if (ui.button("back", 20, 20, 90, 90, null, "ic_back", Ui.ACCENT)) back();
            return;
        }
        // swipe handling
        float cardW = Math.min(980, W - 260);
        if (ui.down && ui.dragging && Math.abs(ui.px - ui.startX) > Math.abs(ui.py - ui.startY) && ui.startY > 110 && ui.startY < Ui.H - 120) {
            if (!dragging) { dragging = true; dragStartPos = pos; }
            pos = dragStartPos - (ui.px - ui.startX) / cardW;
            pos = Math.max(-0.3f, Math.min(n - 0.7f, pos));
        } else if (dragging && !ui.down) {
            dragging = false;
            float d = pos - dragStartPos;
            if (d > 0.15f) page = Math.min(n - 1, Math.round(dragStartPos) + 1);
            else if (d < -0.15f) page = Math.max(0, Math.round(dragStartPos) - 1);
            else page = Math.round(dragStartPos);
            g.save.setI("ui.lastPage", page);
        }
        if (!dragging) pos += (page - pos) * Math.min(1, dt * 10);

        for (int i = Math.max(0, (int) pos - 1); i <= Math.min(n - 1, (int) pos + 2); i++) {
            float off = (i - pos) * (cardW + 60);
            if (Math.abs(off) > W) continue;
            drawCard(g.library.official.get(i), i, W / 2 + off - cardW / 2, 120, cardW, 470);
        }
        // arrows
        if (page > 0 && ui.button("prev", 14, 300, 90, 120, null, "ic_prev", Ui.ACCENT)) {
            page--; g.sfx(Sfx.CLICK); g.save.setI("ui.lastPage", page);
        }
        if (page < n - 1 && ui.button("next", W - 104, 300, 90, 120, null, "ic_next", Ui.ACCENT)) {
            page++; g.sfx(Sfx.CLICK); g.save.setI("ui.lastPage", page);
        }
        // dots
        float dx = W / 2 - (n - 1) * 14;
        for (int i = 0; i < n; i++) {
            ui.b.setColor(i == page ? 0xffffffff : 0x55ffffff, 1f);
            ui.b.drawCentered(ui.b.atlas.get("circle"), dx + i * 28, Ui.H - 40, i == page ? 16 : 11, i == page ? 16 : 11, 0);
        }
        if (ui.button("back", 20, 16, 90, 90, null, "ic_back", Ui.ACCENT)) back();
        ui.textGlow("SELECT LEVEL", W / 2, 30, 50, Ui.ACCENT, Font.CENTER);
    }

    private void drawCard(Level l, int idx, float x, float y, float w, float h) {
        SaveData s = g.save;
        int dc = Level.DIFF_COLORS[Math.max(0, Math.min(6, l.difficulty))];
        ui.panel(x, y, w, h, 0xf00a1024, dc, 34);
        // difficulty badge
        ui.glow(x + 120, y + 130, 260, 260, dc, 0.4f);
        ui.b.setColor(dc, 1f);
        ui.b.drawCentered(ui.b.atlas.get("diff_" + Math.max(0, Math.min(6, l.difficulty))), x + 120, y + 120, 150, 150, 0);
        ui.text(Level.DIFF_NAMES[Math.max(0, Math.min(6, l.difficulty))], x + 120, y + 205, 26, dc, Font.CENTER);
        // stars
        ui.icon("ic_star", x + 98, y + 262, 34, s.completed(l.key) ? Ui.WARN : 0x66ffffff);
        ui.text("" + l.stars, x + 122, y + 246, 30, 0xffffffff, Font.LEFT);
        // title
        ui.textGlow(l.name, x + 240, y + 40, 58, dc, Font.LEFT);
        ui.text("Song: " + Songs.get(l.song).name, x + 240, y + 112, 24, Ui.DIM, Font.LEFT);
        String modeInfo = l.platformer ? "Platformer" : (l.twoPlayer ? "2-Player ready" : Objs.MODE_NAMES[l.startMode] + " start");
        ui.text(modeInfo + "   |   Attempts: " + s.attempts(l.key), x + 240, y + 146, 24, Ui.DIM, Font.LEFT);
        // progress
        float bx = x + 240, bw = w - 280;
        if (l.platformer) {
            float bt = s.bestTime(l.key);
            ui.text(s.completed(l.key) ? "Best time: " + String.format(java.util.Locale.US, "%.2fs", bt) : "Not completed", bx, y + 196, 26, 0xffffffff, Font.LEFT);
        } else {
            ui.text("Normal", bx, y + 190, 22, Ui.DIM, Font.LEFT);
            ui.progressBar(bx + 110, y + 192, bw - 190, 22, s.best(l.key) / 100f, Ui.ACCENT);
            ui.text(s.best(l.key) + "%", bx + bw, y + 190, 22, 0xffffffff, Font.RIGHT);
            ui.text("Practice", bx, y + 226, 22, Ui.DIM, Font.LEFT);
            ui.progressBar(bx + 110, y + 228, bw - 190, 22, s.practiceBest(l.key) / 100f, Ui.GOOD);
            ui.text(s.practiceBest(l.key) + "%", bx + bw, y + 226, 22, 0xffffffff, Font.RIGHT);
        }
        // coins
        int coins = l.countCoins();
        int mask = s.coinsMask(l.key);
        for (int i = 0; i < coins; i++) {
            boolean got = (mask & (1 << i)) != 0;
            ui.b.setColor(got ? 0xffffd65a : 0x40ffffff, 1f);
            ui.b.drawCentered(ui.b.atlas.get("coin"), bx + 24 + i * 56, y + 290, 46, 46, 0);
        }
        if (s.completed(l.key)) {
            ui.icon("ic_check", x + w - 60, y + 60, 56, Ui.GOOD);
        }
        // buttons
        boolean centered = Math.abs(idx - pos) < 0.3f;
        if (centered) {
            if (ui.button("play" + idx, x + 40, y + h - 120, w / 2 - 60, 90, "Play", "ic_play", Ui.GOOD)) {
                g.sfx(Sfx.CLICK);
                g.setScreen(new GameScreen(g, l, GameScreen.MODE_OFFICIAL, false, -1, null));
            }
            if (ui.button("practice" + idx, x + w / 2 + 20, y + h - 120, w / 2 - 60, 90, "Practice", "ic_diamond", Ui.ACCENT)) {
                g.sfx(Sfx.CLICK);
                g.setScreen(new GameScreen(g, l, GameScreen.MODE_OFFICIAL, true, -1, null));
            }
        } else {
            ui.panel(x + 40, y + h - 120, w - 80, 90, Col.mul(dc, 0.15f), 0, 30);
        }
    }
}
