package com.pulsevector.desktop;

import com.pulsevector.core.Game;
import com.pulsevector.core.game.Level;
import com.pulsevector.core.screens.*;

/** Renders every screen to PNG files for visual inspection. */
public final class Shots {
    public static void main(String[] args) throws Exception {
        String out = args[0];
        String storage = args.length > 1 ? args[1] : out + "/storage";
        int w = args.length > 2 ? Integer.parseInt(args[2]) : 1600, h = args.length > 3 ? Integer.parseInt(args[3]) : 720;
        new java.io.File(out).mkdirs();
        Harness hn = new Harness("app/src/main/assets", storage, w, h);
        Game g = hn.game;
        hn.frames(40);
        hn.shot(out + "/menu.png");
        g.setScreenNow(new LevelSelectScreen(g, null));
        hn.frames(30);
        hn.shot(out + "/levels.png");
        g.setScreenNow(new GarageScreen(g));
        hn.frames(20);
        hn.shot(out + "/garage.png");
        g.setScreenNow(new AchievementsScreen(g));
        hn.frames(20);
        hn.shot(out + "/achievements.png");
        g.setScreenNow(new StatsScreen(g));
        hn.frames(20);
        hn.shot(out + "/stats.png");
        g.setScreenNow(new SettingsScreen(g));
        hn.frames(20);
        hn.shot(out + "/settings.png");
        g.setScreenNow(new CreateScreen(g));
        hn.frames(20);
        hn.shot(out + "/create.png");
        if (!g.library.official.isEmpty()) {
            for (int i = 0; i < g.library.official.size(); i++) {
                Level l = g.library.official.get(i);
                g.setScreenNow(new GameScreen(g, l, 0, false, -1, null));
                int f = args.length > 4 ? Integer.parseInt(args[4]) : 150;
                hn.frames(f);
                hn.shot(out + "/game_" + i + ".png");
            }
            g.setScreenNow(new EditorScreen(g, g.library.official.get(0).copy()));
            hn.frames(20);
            hn.shot(out + "/editor.png");
        } else {
            g.setScreenNow(new EditorScreen(g, new Level()));
            hn.frames(20);
            hn.shot(out + "/editor.png");
        }
        System.out.println("missing regions: " + hn.atlas.missing);
    }
}
