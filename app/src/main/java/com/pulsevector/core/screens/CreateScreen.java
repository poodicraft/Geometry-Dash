package com.pulsevector.core.screens;

import com.pulsevector.core.Game;
import com.pulsevector.core.Platform;
import com.pulsevector.core.Screen;
import com.pulsevector.core.audio.Sfx;
import com.pulsevector.core.game.Level;
import com.pulsevector.core.game.LevelIO;
import com.pulsevector.core.gfx.Font;
import com.pulsevector.core.save.Progress;
import com.pulsevector.core.ui.Ui;

import java.util.HashMap;

/** "My Levels": create, edit, play, rename, duplicate, share and delete custom levels. */
public final class CreateScreen extends Screen {
    private String confirmDelete;
    private final HashMap<String, String> names = new HashMap<String, String>();
    private final HashMap<String, Integer> sizes = new HashMap<String, Integer>();
    private String message;
    private float messageT;

    public CreateScreen(Game g) {
        super(g);
        g.library.refreshCustom();
    }

    @Override
    public void show() { g.playMenuMusic(); }

    @Override
    public void back() {
        if (confirmDelete != null) { confirmDelete = null; return; }
        g.sfx(Sfx.BACK);
        g.setScreen(new MainMenuScreen(g));
    }

    private String name(String key) {
        String n = names.get(key);
        if (n == null) {
            n = g.library.customName(key);
            names.put(key, n);
        }
        return n;
    }

    private int size(String key) {
        Integer s = sizes.get(key);
        if (s == null) {
            String txt = g.platform.readFile(key + ".pvl");
            int c = 0;
            if (txt != null) {
                int i = txt.indexOf("#objects");
                if (i >= 0) for (int k = i; k < txt.length(); k++) if (txt.charAt(k) == '\n') c++;
                c = Math.max(0, c - 1);
            }
            s = c;
            sizes.put(key, s);
        }
        return s;
    }

    private void flash(String m) {
        message = m;
        messageT = 2.5f;
    }

    @Override
    public void frame(float dt) {
        float W = ui.W;
        if (ui.button("back", 20, 16, 90, 90, null, "ic_back", Ui.ACCENT)) back();
        ui.textGlow("MY LEVELS", W / 2, 30, 50, Ui.WARN, Font.CENTER);
        if (ui.button("new", W - 320, 22, 300, 80, "New level", "ic_plus", Ui.GOOD)) {
            g.sfx(Sfx.CLICK);
            Level l = new Level();
            l.name = "My Level " + (g.library.customKeys.size() + 1);
            l.key = g.library.newKey();
            g.library.saveCustom(l);
            g.progress.addStat(Progress.S_CREATED, 1);
            g.setScreen(new EditorScreen(g, l));
        }
        if (ui.button("import", W - 560, 22, 220, 80, "Import", "ic_copy", Ui.ACCENT)) {
            String clip = g.platform.readClipboard();
            if (clip != null && clip.startsWith("PVLEVEL")) {
                Level l = LevelIO.read(clip);
                l.key = g.library.newKey();
                g.library.saveCustom(l);
                names.clear();
                sizes.clear();
                flash("Imported \"" + l.name + "\"");
                g.sfx(Sfx.UNLOCK);
            } else {
                flash("Clipboard has no level data");
                g.sfx(Sfx.BACK);
            }
        }
        float x = 80, y0 = 130, w = W - 160, h = Ui.H - 150;
        float rowH = 120;
        int n = g.library.customKeys.size();
        if (n == 0) {
            ui.text("No custom levels yet.\nTap \"New level\" to open the editor.", W / 2, 300, 34, Ui.DIM, Font.CENTER);
        }
        float off = ui.beginScroll("levels", x, y0, w, h, n * rowH);
        for (int i = 0; i < n; i++) {
            final String key = g.library.customKeys.get(i);
            float y = y0 + i * rowH - off;
            if (y > Ui.H || y + rowH < y0 - 10) continue;
            ui.panel(x, y, w, rowH - 14, 0xe0101830, 0xff3a4462, 24);
            ui.text(name(key), x + 30, y + 14, 34, 0xffffffff, Font.LEFT);
            String info = size(key) + " objects";
            int best = g.save.best(key);
            if (g.save.completed(key)) info += "  |  completed";
            else if (best > 0) info += "  |  best " + best + "%";
            ui.text(info, x + 30, y + 60, 22, Ui.DIM, Font.LEFT);
            float bx = x + w - 20;
            float bs = 86;
            bx -= bs;
            if (ui.button("del" + key, bx, y + 10, bs, bs, null, "ic_trash", Ui.BAD)) { confirmDelete = key; g.sfx(Sfx.CLICK); }
            bx -= bs + 10;
            if (ui.button("share" + key, bx, y + 10, bs, bs, null, "ic_copy", 0xffaab4d0)) {
                String txt = g.platform.readFile(key + ".pvl");
                if (txt != null) { g.platform.copyToClipboard(txt); flash("Level copied to clipboard"); }
            }
            bx -= bs + 10;
            if (ui.button("dup" + key, bx, y + 10, bs, bs, null, "ic_plus", 0xffaab4d0)) {
                Level l = g.library.loadCustom(key);
                if (l != null) {
                    l.key = g.library.newKey();
                    l.name = l.name + " copy";
                    g.library.saveCustom(l);
                    names.clear();
                    sizes.clear();
                    g.sfx(Sfx.CLICK);
                }
            }
            bx -= bs + 10;
            if (ui.button("ren" + key, bx, y + 10, bs, bs, null, "ic_text", 0xffaab4d0)) {
                g.platform.requestText("Level name", name(key), 28, new Platform.TextCallback() {
                    public void onText(String text) {
                        Level l = g.library.loadCustom(key);
                        if (l != null && text.trim().length() > 0) {
                            l.name = text.trim();
                            g.library.saveCustom(l);
                            names.remove(key);
                        }
                    }
                });
            }
            bx -= 170;
            if (ui.button("play" + key, bx, y + 10, 160, bs, "Play", "ic_play", Ui.GOOD)) {
                Level l = g.library.loadCustom(key);
                if (l != null) { g.sfx(Sfx.CLICK); g.setScreen(new GameScreen(g, l, GameScreen.MODE_CUSTOM, false, -1, null)); }
            }
            bx -= 170;
            if (ui.button("edit" + key, bx, y + 10, 160, bs, "Edit", "ic_edit", Ui.WARN)) {
                Level l = g.library.loadCustom(key);
                if (l != null) { g.sfx(Sfx.CLICK); g.setScreen(new EditorScreen(g, l)); }
            }
        }
        ui.endScroll();
        if (confirmDelete != null) {
            ui.consume();
            ui.dim(0.7f);
            float pw = 700, ph = 260, px = W / 2 - pw / 2, py = Ui.H / 2 - ph / 2;
            ui.panel(px, py, pw, ph, 0xf0101830, Ui.BAD, 28);
            ui.text("Delete \"" + name(confirmDelete) + "\"?", W / 2, py + 40, 34, 0xffffffff, Font.CENTER);
            if (ui.button("d_yes", px + 50, py + 150, 260, 84, "Delete", null, Ui.BAD)) {
                g.library.deleteCustom(confirmDelete);
                confirmDelete = null;
                g.sfx(Sfx.DELETE);
            }
            if (ui.button("d_no", px + pw - 310, py + 150, 260, 84, "Cancel", null, Ui.GOOD)) confirmDelete = null;
        }
        if (message != null && messageT > 0) {
            messageT -= dt;
            float mw = g.font.width(message, 28) + 80;
            ui.panel(W / 2 - mw / 2, Ui.H - 100, mw, 66, 0xf0201028, Ui.ACCENT, 20);
            ui.text(message, W / 2, Ui.H - 84, 28, 0xffffffff, Font.CENTER);
        }
    }
}
