package com.pulsevector.core;

import com.pulsevector.core.audio.Mixer;
import com.pulsevector.core.audio.Sfx;
import com.pulsevector.core.audio.SongPlayer;
import com.pulsevector.core.game.Level;
import com.pulsevector.core.gfx.Atlas;
import com.pulsevector.core.gfx.Batch;
import com.pulsevector.core.gfx.Col;
import com.pulsevector.core.gfx.Font;
import com.pulsevector.core.gfx.RenderBackend;
import com.pulsevector.core.render.Background;
import com.pulsevector.core.render.Fx;
import com.pulsevector.core.render.PlayerRenderer;
import com.pulsevector.core.save.Progress;
import com.pulsevector.core.save.SaveData;
import com.pulsevector.core.screens.MainMenuScreen;
import com.pulsevector.core.ui.Ui;

import java.util.ArrayList;

/** Root object: owns subsystems, the active screen, transitions and global overlays. */
public final class Game {
    public static final String TITLE = "PULSE VECTOR";
    public static final String VERSION = "1.0";

    public final Platform platform;
    public final Mixer mixer;
    public SaveData save;
    public Progress progress;
    public LevelLibrary library;
    public Batch batch;
    public Atlas atlas;
    public Font font;
    public Ui ui;
    public Background background;
    public PlayerRenderer playerRenderer;
    public Fx menuFx;
    public int width = 1280, height = 720;

    private Screen screen, pending;
    private float fade = 1f;      // 1 = black
    private boolean fadingOut;
    private int primaryPointer = -1;
    private float saveTimer;
    private float fpsTimer;
    private int fpsFrames;
    public int fps;
    public float menuTime;
    public int menuBgStyle;
    private final ArrayList<String[]> toasts = new ArrayList<String[]>();
    private float toastT;
    private boolean initialized;
    public final ArrayList<Runnable> pendingTasks = new ArrayList<Runnable>();

    /** When >= 0, replaces the system clock (deterministic tests / tooling). */
    public long fixedClock = -1;

    /** Monotonic time in nanoseconds; the same clock as touch event timestamps. */
    public long nanoTime() { return fixedClock >= 0 ? fixedClock : System.nanoTime(); }

    public Game(Platform platform, int sampleRate) {
        this.platform = platform;
        this.mixer = new Mixer(sampleRate);
    }

    /** Must be called on the render thread once the backend has loaded the atlas pages. */
    public void init(RenderBackend backend, Atlas atlas, Font font) {
        if (initialized && batch != null) {
            // graphics context recreated: keep all state, only swap the renderer
            batch.setBackend(backend);
            return;
        }
        this.atlas = atlas;
        this.font = font;
        if (!initialized) {
            save = new SaveData(platform);
            progress = new Progress(save);
            library = new LevelLibrary(platform);
            int n = library.official.size();
            progress.officialKeys = new String[n];
            progress.officialStars = new int[n];
            int coins = 0;
            for (int i = 0; i < n; i++) {
                Level l = library.official.get(i);
                progress.officialKeys[i] = l.key;
                progress.officialStars[i] = l.stars;
                coins += l.countCoins();
            }
            progress.totalLevels = n;
            progress.totalCoins = coins;
            applySettings();
        }
        batch = new Batch(backend, atlas);
        ui = new Ui(batch, font);
        ui.resize(width, height);
        background = new Background();
        background.init(batch);
        playerRenderer = new PlayerRenderer();
        playerRenderer.init(batch);
        menuFx = new Fx();
        menuFx.init(batch);
        loadIconSelection();
        if (!initialized) {
            initialized = true;
            screen = new MainMenuScreen(this);
            screen.show();
            fade = 1f;
        }
    }

    public boolean isInitialized() { return initialized; }

    public void loadIconSelection() {
        for (int m = 0; m < 8; m++) playerRenderer.icon[m] = progress.selectedIcon(m);
        playerRenderer.color1 = progress.color1();
        playerRenderer.color2 = progress.color2();
        playerRenderer.glowOn = progress.glow();
    }

    public void applySettings() {
        mixer.musicVolume = save.musicVolume();
        mixer.sfxVolume = save.sfxVolume();
        mixer.userOffset = save.audioOffset();
    }

    public void resize(int w, int h) {
        width = Math.max(1, w);
        height = Math.max(1, h);
        if (ui != null) ui.resize(width, height);
    }

    public void setScreen(Screen s) {
        if (s == null) return;
        pending = s;
        fadingOut = true;
    }

    public void setScreenNow(Screen s) {
        if (screen != null) screen.hide();
        screen = s;
        screen.show();
        pending = null;
        fadingOut = false;
    }

    public Screen screen() { return screen; }

    public void sfx(int id) { mixer.play(id); }

    public void vibrate(int ms) {
        if (save.vibration()) platform.vibrate(ms);
    }

    public void toast(String title, String sub) {
        toasts.add(new String[]{title, sub});
    }

    public void playMenuMusic() {
        if (!mixer.isPlaying(0)) mixer.playSong(0, 0, true);
    }

    // ------------------------------------------------------------------ frame
    public void frame(float dt) {
        if (!initialized) return;
        if (dt > 0.1f) dt = 0.1f;
        if (!pendingTasks.isEmpty()) {
            ArrayList<Runnable> t = new ArrayList<Runnable>(pendingTasks);
            pendingTasks.clear();
            for (Runnable r : t) r.run();
        }
        menuTime += dt;
        fpsTimer += dt;
        fpsFrames++;
        if (fpsTimer >= 0.5f) {
            fps = Math.round(fpsFrames / fpsTimer);
            fpsFrames = 0;
            fpsTimer = 0;
        }
        ui.beginFrame(dt);
        batch.begin(width, height, 0xff000000);
        if (!screen.ownBackground()) drawMenuBackground(dt);
        ui.begin();
        screen.frame(dt);
        ui.begin();
        drawToasts(dt);
        if (save.showFps()) ui.textOutlined(fps + " FPS", 12, Ui.H - 34, 22, 0xffffffff, Font.LEFT);
        // transitions
        if (fadingOut) {
            fade = Math.min(1f, fade + dt * 5f);
            if (fade >= 1f && pending != null) {
                if (screen != null) screen.hide();
                screen = pending;
                pending = null;
                screen.show();
                fadingOut = false;
            }
        } else if (fade > 0) {
            fade = Math.max(0f, fade - dt * 4f);
        }
        if (fade > 0) {
            ui.begin();
            ui.dim(fade);
        }
        batch.end();
        ui.endFrame(dt);
        // progress bookkeeping
        progress.checkAchievements();
        while (!progress.newlyUnlocked.isEmpty()) {
            Progress.Achievement a = progress.newlyUnlocked.remove(0);
            toast("Achievement: " + a.title, a.desc);
            sfx(Sfx.ACHIEVE);
        }
        saveTimer += dt;
        if (saveTimer > 8f) {
            saveTimer = 0;
            save.save();
        }
    }

    public void drawMenuBackground(float dt) {
        SongPlayer sp = mixer.current();
        float pulse = sp != null ? sp.kickPulse(mixer.musicTime()) : 0;
        int bg = Col.hsv(275 + 30 * (float) Math.sin(menuTime * 0.05f), 0.72f, 0.40f);
        background.draw(batch, menuBgStyle, bg, menuTime * 4f, 0, menuTime, pulse, width, height);
    }

    private void drawToasts(float dt) {
        if (toasts.isEmpty()) return;
        toastT += dt;
        String[] t = toasts.get(0);
        float dur = 3.2f;
        float a = Math.min(1, Math.min(toastT * 4, (dur - toastT) * 4));
        float w = Math.max(font.width(t[0], 30), font.width(t[1], 22)) + 140;
        float x = ui.W / 2 - w / 2, y = 20 - (1 - a) * 120;
        ui.panel(x, y, w, 96, 0xf0141c34, Ui.WARN, 24);
        ui.icon("ic_trophy", x + 50, y + 48, 54, Ui.WARN);
        ui.text(t[0], x + 92, y + 14, 30, 0xffffffff, Font.LEFT);
        ui.text(t[1], x + 92, y + 54, 22, Ui.DIM, Font.LEFT);
        if (toastT >= dur) {
            toasts.remove(0);
            toastT = 0;
        }
    }

    // ------------------------------------------------------------------ input
    /** Touch in pixels; action: Screen.DOWN/MOVE/UP/CANCEL. */
    public void touch(int action, int pointer, float pxX, float pxY, long timeNanos) {
        if (!initialized) return;
        float x = pxX / ui.scale, y = pxY / ui.scale;
        if (fade > 0.6f && action == Screen.DOWN) return;
        boolean handled = screen.touch(action, pointer, x, y, timeNanos);
        if (action == Screen.DOWN && primaryPointer < 0) {
            primaryPointer = pointer;
            if (!handled) ui.pointerDown(x, y);
        } else if (pointer == primaryPointer) {
            if (action == Screen.MOVE) ui.pointerMove(x, y);
            else if (action == Screen.UP || action == Screen.CANCEL) {
                if (action == Screen.CANCEL) ui.consume();
                ui.pointerUp(x, y);
                primaryPointer = -1;
            }
        }
    }

    public void back() {
        if (!initialized || pending != null) return;
        screen.back();
    }

    public void pause() {
        if (!initialized) return;
        screen.pause();
        mixer.stopMusic(0);
        save.forceSave();
    }

    public void resume() {
        if (!initialized) return;
        if (!(screen instanceof com.pulsevector.core.screens.GameScreen)
                && !(screen instanceof com.pulsevector.core.screens.EditorScreen)) playMenuMusic();
    }

    /** Hardware key / keyboard jump. */
    public void key(boolean down, int code) {
        if (!initialized) return;
        if (screen instanceof com.pulsevector.core.screens.GameScreen) {
            ((com.pulsevector.core.screens.GameScreen) screen).key(down, code);
        }
    }

    public void exit() {
        save.forceSave();
        platform.exit();
    }
}
