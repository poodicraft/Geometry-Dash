package com.pulsevector.core.screens;

import com.pulsevector.core.Game;
import com.pulsevector.core.Screen;
import com.pulsevector.core.audio.Sfx;
import com.pulsevector.core.game.Objs;
import com.pulsevector.core.gfx.Font;
import com.pulsevector.core.ui.Ui;

/** Title screen with animated demo runner. */
public final class MainMenuScreen extends Screen {
    private float t;
    private boolean confirmExit;
    private float runY, runVy, runRot;
    private int runMode;
    private float runModeT;
    private float[] obstacles = {14, 26, 31, 44};

    public MainMenuScreen(Game g) {
        super(g);
    }

    @Override
    public void show() {
        g.playMenuMusic();
        g.menuBgStyle = (int) (System.currentTimeMillis() / 1000 % 6);
    }

    @Override
    public void back() {
        confirmExit = !confirmExit;
    }

    @Override
    public void frame(float dt) {
        t += dt;
        float W = ui.W;
        drawRunner(dt);
        // title
        float ty = 70 + (float) Math.sin(t * 1.4f) * 6;
        ui.glow(W / 2, ty + 50, 900, 260, Ui.ACCENT, 0.35f);
        ui.textGlow(Game.TITLE, W / 2, ty, 104, Ui.ACCENT, Font.CENTER);
        ui.text("a neon rhythm runner", W / 2, ty + 122, 28, Ui.DIM, Font.CENTER);
        // stars / coins
        ui.icon("ic_star", W - 210, 40, 36, Ui.WARN);
        ui.text("" + g.progress.stars(), W - 184, 24, 30, 0xffffffff, Font.LEFT);
        ui.icon("coin", W - 100, 40, 36, 0xffffd65a);
        ui.text("" + g.progress.coins(), W - 74, 24, 30, 0xffffffff, Font.LEFT);

        float cy = 380;
        if (ui.roundButton("play", W / 2, cy, 105, "ic_play", Ui.GOOD)) {
            g.sfx(Sfx.CLICK);
            g.setScreen(new LevelSelectScreen(g, null));
        }
        ui.text("PLAY", W / 2, cy + 115, 30, 0xffffffff, Font.CENTER);
        if (ui.roundButton("garage", W / 2 - 280, cy, 75, "ic_person", Ui.ACCENT2)) {
            g.sfx(Sfx.CLICK);
            g.setScreen(new GarageScreen(g));
        }
        ui.text("GARAGE", W / 2 - 280, cy + 88, 26, 0xffffffff, Font.CENTER);
        if (ui.roundButton("create", W / 2 + 280, cy, 75, "ic_edit", Ui.WARN)) {
            g.sfx(Sfx.CLICK);
            g.setScreen(new CreateScreen(g));
        }
        ui.text("CREATE", W / 2 + 280, cy + 88, 26, 0xffffffff, Font.CENTER);

        float by = Ui.H - 120;
        float bs = 92;
        if (ui.button("ach", 24, by, bs, bs, null, "ic_trophy", Ui.WARN)) { g.sfx(Sfx.CLICK); g.setScreen(new AchievementsScreen(g)); }
        if (ui.button("stats", 24 + bs + 16, by, bs, bs, null, "ic_chart", Ui.ACCENT)) { g.sfx(Sfx.CLICK); g.setScreen(new StatsScreen(g)); }
        if (ui.button("settings", W - 24 - bs, by, bs, bs, null, "ic_gear", 0xffaab4d0)) { g.sfx(Sfx.CLICK); g.setScreen(new SettingsScreen(g)); }
        if (ui.button("exit", W - 24 - bs * 2 - 16, by, bs, bs, null, "ic_x", Ui.BAD)) { g.sfx(Sfx.CLICK); confirmExit = true; }

        if (confirmExit) {
            ui.dim(0.6f);
            float pw = 600, ph = 260;
            float px = W / 2 - pw / 2, py = Ui.H / 2 - ph / 2;
            ui.panel(px, py, pw, ph, 0xf0101830, Ui.BAD, 28);
            ui.text("Quit the game?", W / 2, py + 40, 40, 0xffffffff, Font.CENTER);
            if (ui.button("ex_yes", px + 50, py + 140, 230, 84, "Quit", null, Ui.BAD)) g.exit();
            if (ui.button("ex_no", px + pw - 280, py + 140, 230, 84, "Stay", null, Ui.GOOD)) confirmExit = false;
        }
    }

    /** A little auto-playing icon running along the bottom of the menu. */
    private void drawRunner(float dt) {
        float W = ui.W;
        float groundY = Ui.H - 150;
        runModeT += dt;
        if (runModeT > 6f) {
            runModeT = 0;
            runMode = (runMode + 1) % 3;
        }
        float speed = 260;
        float scroll = t * speed;
        float px = W * 0.3f;
        // obstacles
        for (int i = 0; i < 6; i++) {
            float span = 1600;
            float ox = ((i * 360 + 900) - scroll) % span;
            if (ox < 0) ox += span;
            if (ox > W + 60) continue;
            ui.b.setColor(0xffffffff, 0.75f);
            ui.b.drawCentered(ui.b.atlas.get("spike_o"), ox, groundY - 28, 56, 56, 0);
            // auto jump
            float dist = ox - px;
            if (dist > 40 && dist < 75 && runY == 0) {
                runVy = 620;
            }
        }
        ui.rect(0, groundY, W, 3, 0x88ffffff);
        // physics (y up as negative)
        runVy -= 2400 * dt;
        runY += runVy * dt;
        if (runY < 0) { runY = 0; runVy = 0; }
        if (runY > 0) runRot += 400 * dt;
        else runRot = Math.round(runRot / 90f) * 90f;
        int mode = runMode == 0 ? Objs.CUBE : (runMode == 1 ? Objs.BALL : Objs.ROBOT);
        float rot = mode == Objs.BALL ? t * 300 : (mode == Objs.ROBOT ? 0 : runRot);
        g.playerRenderer.drawIcon(ui.b, mode, g.progress.selectedIcon(mode), px, groundY - 28 - runY, 56, rot, false, false,
                g.playerRenderer.color1, g.playerRenderer.color2, g.playerRenderer.glowOn, 1f, t * 2);
    }
}
