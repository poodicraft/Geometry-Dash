package com.pulsevector.core.screens;

import com.pulsevector.core.Game;
import com.pulsevector.core.Screen;
import com.pulsevector.core.audio.Sfx;
import com.pulsevector.core.audio.SongPlayer;
import com.pulsevector.core.game.Channels;
import com.pulsevector.core.game.Level;
import com.pulsevector.core.game.Objs;
import com.pulsevector.core.game.Player;
import com.pulsevector.core.game.World;
import com.pulsevector.core.gfx.Batch;
import com.pulsevector.core.gfx.Col;
import com.pulsevector.core.gfx.Font;
import com.pulsevector.core.render.Camera;
import com.pulsevector.core.render.Fx;
import com.pulsevector.core.render.WorldRenderer;
import com.pulsevector.core.save.Progress;
import com.pulsevector.core.save.SaveData;
import com.pulsevector.core.ui.Ui;

import java.util.ArrayList;

/** Gameplay: normal runs, practice mode, editor playtests. */
public final class GameScreen extends Screen implements World.Listener {
    public static final int MODE_OFFICIAL = 0, MODE_CUSTOM = 1, MODE_PLAYTEST = 2;
    private static final long TICK_NS = 1_000_000_000L / 240;

    private final Level level;
    private final int mode;
    private boolean practice;
    private final World world;
    private final Camera cam = new Camera();
    private final Fx fx = new Fx();
    private final WorldRenderer wr = new WorldRenderer();
    private final Screen returnTo;
    private final int startPos;
    private final SaveData save;
    private final Progress progress;

    private static final int PLAYING = 0, DEAD = 1, COMPLETE = 2;
    private int state = PLAYING;
    private boolean paused;
    private float stateT;
    private long simNanos;
    private long lastFrameNanos;
    private float interp;
    private int attempt = 1;
    private int sessionJumps;
    private float sessionTime;
    private float flash;
    private float attemptTextX;
    private final ArrayList<World.Snapshot> checkpoints = new ArrayList<World.Snapshot>();
    private float autoCpTimer;
    private World.Snapshot objectCheckpoint;
    private int newBest = -1;
    private int coinsThisRun;
    private boolean newCoins;
    private int completeStars;
    private float levelTimeAtComplete;
    private boolean completeShown;

    // input
    private static final int R_NONE = 0, R_P1 = 1, R_P2 = 2, R_LEFT = 3, R_RIGHT = 4, R_UI = 5;
    private final int[] pointerRole = new int[16];
    private final ArrayList<long[]> events = new ArrayList<long[]>(); // {time, type(0 press,1 release,2 move), player/val}
    private boolean leftHeld, rightHeld;
    private boolean keyHeld;

    public GameScreen(Game g, Level level, int mode, boolean practice, int startPos, Screen returnTo) {
        super(g);
        this.level = level;
        this.mode = mode;
        this.practice = practice;
        this.startPos = startPos;
        this.returnTo = returnTo;
        this.save = g.save;
        this.progress = g.progress;
        world = new World(level);
        world.listener = this;
        fx.init(g.batch);
        fx.quality = g.save.particleQuality() / 2f;
        wr.init(g.batch);
        wr.showHitboxes = g.save.showHitboxes();
        wr.savedCoins = mode == MODE_OFFICIAL ? save.coinsMask(level.key) : 0;
        if (mode != MODE_PLAYTEST) attempt = save.attempts(level.key) + 1;
    }

    @Override
    public boolean ownBackground() { return true; }

    @Override
    public void show() {
        g.mixer.stopMusic(0.1f);
        startAttempt(true);
    }

    @Override
    public void hide() {
        recordProgress(false);
        g.save.save();
    }

    private void startAttempt(boolean fresh) {
        fx.clear();
        g.playerRenderer.resetTrails();
        boolean restored = false;
        if (practice && !checkpoints.isEmpty()) {
            world.restore(checkpoints.get(checkpoints.size() - 1));
            restored = true;
        } else if (objectCheckpoint != null) {
            world.restore(objectCheckpoint);
            restored = true;
        } else {
            world.reset(startPos);
        }
        world.p1.holding = false;
        if (world.p2 != null) world.p2.holding = false;
        // keep holding if a pointer is still down
        for (int i = 0; i < pointerRole.length; i++) {
            if (pointerRole[i] == R_P1) world.press(0);
            if (pointerRole[i] == R_P2) world.press(1);
        }
        if (keyHeld) world.press(0);
        world.setMove((rightHeld ? 1 : 0) - (leftHeld ? 1 : 0));
        cam.setScreen(g.width, g.height);
        cam.snap(world);
        state = PLAYING;
        stateT = 0;
        simNanos = g.nanoTime();
        lastFrameNanos = simNanos;
        events.clear();
        autoCpTimer = 0;
        attemptTextX = world.p1.x + 6;
        if (!restored) coinsThisRun = 0;
        // music
        float t = level.songOffset + world.time;
        if (practice && !g.save.practiceMusic()) {
            if (!g.mixer.isPlaying(11)) g.mixer.playSong(11, 0, true);
        } else {
            g.mixer.playSong(level.song, t, true);
        }
        if (mode != MODE_PLAYTEST && !fresh) save.addI("lv." + level.key + ".att", 1);
        if (!fresh) g.progress.addStat(Progress.S_ATTEMPTS, 1);
        if (fresh && mode != MODE_PLAYTEST) {
            save.addI("lv." + level.key + ".att", 1);
            g.progress.addStat(Progress.S_ATTEMPTS, 1);
        }
    }

    // ------------------------------------------------------------------ World.Listener
    @Override
    public void onJump(Player p) {
        sessionJumps++;
        progress.addStat(Progress.S_JUMPS, 1);
        if (mode != MODE_PLAYTEST) save.addI("lv." + level.key + ".jumps", 1);
        if (p.mode == Objs.CUBE || p.mode == Objs.ROBOT) fx.dust(p.x, p.y - p.up() * p.size() * .5f, p.up(), g.playerRenderer.color1);
    }

    @Override
    public void onDeath(Player p) {
        state = DEAD;
        stateT = 0;
        int c1 = p.isSecond ? g.playerRenderer.color2 : g.playerRenderer.color1;
        int c2 = p.isSecond ? g.playerRenderer.color1 : g.playerRenderer.color2;
        fx.explosion(p.x, p.y, c1, c2);
        if (g.save.screenShake()) cam.shake = 0.6f;
        if (g.save.flashOnDeath()) flash = 0.5f;
        g.mixer.stopMusic(0.08f);
        g.sfx(Sfx.DEATH);
        g.vibrate(45);
        progress.addStat(Progress.S_DEATHS, 1);
        progress.addStat(Progress.S_DISTANCE, (int) Math.max(0, world.p1.x));
        recordProgress(false);
    }

    @Override
    public void onOrb(Player p, float x, float y, int color) {
        fx.orbHit(x, y, color);
        progress.addStat(Progress.S_ORBS, 1);
    }

    @Override
    public void onPad(Player p, float x, float y, int color) {
        fx.burst(x, y - 0.3f, color, 10, 6f);
        progress.addStat(Progress.S_PADS, 1);
    }

    @Override
    public void onPortal(Player p, float x, float y, int color, int sub) {
        fx.ring(x, y, 0.5f, 2.5f, 0.35f, color);
        progress.addStat(Progress.S_PORTALS, 1);
        if (sub == Objs.P_DUAL) progress.addStat(Progress.S_DUAL, 1);
        if (sub == Objs.P_TELEPORT) {
            g.playerRenderer.resetTrails();
            fx.burst(p.x, p.y, color, 14, 6f);
        }
    }

    @Override
    public void onCoin(int coin, float x, float y) {
        fx.coin(x, y);
        g.sfx(Sfx.COIN);
        if (coin >= 0) coinsThisRun |= 1 << coin;
    }

    @Override
    public void onComplete() {
        state = COMPLETE;
        stateT = 0;
        levelTimeAtComplete = world.time;
        fx.fireworks(world.p1.x, world.p1.y + 2);
        g.sfx(Sfx.COMPLETE);
        g.vibrate(30);
        recordProgress(true);
    }

    @Override
    public void onCheckpointObject(int index, float x, float y) {
        objectCheckpoint = world.snapshot();
        fx.ring(x, y + 0.5f, 0.3f, 2f, 0.4f, 0xff3aff7a);
        g.sfx(Sfx.CHECKPOINT);
    }

    @Override
    public void onSpiderTeleport(Player p, float x, float fromY, float toY) {
        fx.streak(x, fromY, toY, p.isSecond ? g.playerRenderer.color2 : g.playerRenderer.color1);
    }

    // ------------------------------------------------------------------ progress
    private boolean recorded;

    private void recordProgress(boolean completed) {
        if (mode == MODE_PLAYTEST) return;
        String k = level.key;
        int pct = completed ? 100 : (int) (world.progress() * 100);
        if (level.platformer && !completed) pct = 0;
        if (practice) {
            if (pct > save.practiceBest(k)) save.setI("lv." + k + ".pbest", pct);
            if (completed) progress.addStat(Progress.S_PRACTICE, 1);
        } else {
            if (pct > save.best(k)) {
                save.setI("lv." + k + ".best", pct);
                newBest = pct;
            }
            if (completed) {
                boolean first = !save.completed(k);
                save.setB("lv." + k + ".done", true);
                int oldMask = save.coinsMask(k);
                int mask = oldMask | coinsThisRun;
                newCoins = mask != oldMask;
                save.setI("lv." + k + ".coins", mask);
                float bt = save.bestTime(k);
                if (bt <= 0 || world.time < bt) save.setF("lv." + k + ".time", world.time);
                if (first) {
                    completeStars = level.stars;
                    if (mode == MODE_OFFICIAL) progress.addStat(Progress.S_COMPLETED, 1);
                    else progress.addStat(Progress.S_CUSTOM_DONE, 1);
                }
            }
        }
        progress.addStat(Progress.S_TIME, (int) sessionTime);
        sessionTime -= (int) sessionTime;
    }

    // ------------------------------------------------------------------ input
    @Override
    public boolean touch(int action, int pointer, float x, float y, long t) {
        if (pointer < 0 || pointer >= pointerRole.length) return false;
        if (paused || state == COMPLETE) {
            return false;
        }
        if (action == DOWN) {
            if (hudHit(x, y)) {
                pointerRole[pointer] = R_UI;
                return false;
            }
            if (state == DEAD) {
                if (stateT > 0.25f) restartNow();
                pointerRole[pointer] = R_P1;
                return true;
            }
            int role = R_P1;
            if (level.platformer) {
                float bs = 150;
                if (y > Ui.H - bs * 1.4f && x < bs * 2.4f) {
                    role = x < bs * 1.2f ? R_LEFT : R_RIGHT;
                }
            }
            if (role == R_P1 && level.twoPlayer && x < ui.W / 2) role = R_P2;
            pointerRole[pointer] = role;
            if (role == R_LEFT) { leftHeld = true; events.add(new long[]{t, 2, 0}); }
            else if (role == R_RIGHT) { rightHeld = true; events.add(new long[]{t, 2, 0}); }
            else events.add(new long[]{t, 0, role == R_P2 ? 1 : 0});
            return true;
        } else if (action == UP || action == CANCEL) {
            int role = pointerRole[pointer];
            pointerRole[pointer] = R_NONE;
            if (role == R_LEFT) { leftHeld = false; events.add(new long[]{t, 2, 0}); }
            else if (role == R_RIGHT) { rightHeld = false; events.add(new long[]{t, 2, 0}); }
            else if (role == R_P1 || role == R_P2) {
                int pl = role == R_P2 ? 1 : 0;
                boolean other = false;
                for (int i = 0; i < pointerRole.length; i++) if (pointerRole[i] == role) other = true;
                if (!other && !(pl == 0 && keyHeld)) events.add(new long[]{t, 1, pl});
            }
            return role != R_UI && role != R_NONE;
        } else if (action == MOVE && level.platformer) {
            int role = pointerRole[pointer];
            if (role == R_LEFT || role == R_RIGHT) {
                float bs = 150;
                int nr = x < bs * 1.2f ? R_LEFT : R_RIGHT;
                if (nr != role) {
                    pointerRole[pointer] = nr;
                    leftHeld = nr == R_LEFT;
                    rightHeld = nr == R_RIGHT;
                    events.add(new long[]{t, 2, 0});
                }
            }
        }
        return pointerRole[pointer] != R_UI;
    }

    public void key(boolean down, int code) {
        long t = g.nanoTime();
        if (paused || state == COMPLETE) return;
        if (code == 1) { leftHeld = down; events.add(new long[]{t, 2, 0}); return; }
        if (code == 2) { rightHeld = down; events.add(new long[]{t, 2, 0}); return; }
        if (down && !keyHeld) {
            keyHeld = true;
            if (state == DEAD) { if (stateT > 0.25f) restartNow(); return; }
            events.add(new long[]{t, 0, 0});
        } else if (!down && keyHeld) {
            keyHeld = false;
            events.add(new long[]{t, 1, 0});
        }
    }

    private boolean hudHit(float x, float y) {
        if (x > ui.W - 110 && y < 110) return true; // pause
        if (practice && y > Ui.H - 130 && x < 260 && !level.platformer) return true;
        if (practice && level.platformer && y > Ui.H - 130 && x > ui.W - 400 && x < ui.W - 160) return true;
        return false;
    }

    private void applyEvent(long[] e) {
        if (e[1] == 0) world.press((int) e[2]);
        else if (e[1] == 1) world.release((int) e[2]);
        else world.setMove((rightHeld ? 1 : 0) - (leftHeld ? 1 : 0));
    }

    private void restartNow() {
        attempt++;
        startAttempt(false);
    }

    @Override
    public void back() {
        if (state == COMPLETE) { exit(); return; }
        paused = !paused;
        if (paused) pauseGame();
        else resumeGame();
    }

    @Override
    public void pause() {
        if (state != COMPLETE && !paused) {
            paused = true;
            pauseGame();
        }
    }

    private float pausedMusicTime;

    private void pauseGame() {
        pausedMusicTime = world.time;
        g.mixer.stopMusic(0.05f);
        for (int i = 0; i < pointerRole.length; i++) if (pointerRole[i] != R_UI) pointerRole[i] = R_NONE;
        world.release(0);
        world.release(1);
        leftHeld = rightHeld = false;
        keyHeld = false;
        world.setMove(0);
    }

    private void resumeGame() {
        paused = false;
        simNanos = g.nanoTime();
        events.clear();
        if (state == PLAYING) {
            if (practice && !g.save.practiceMusic()) g.mixer.playSong(11, 0, true);
            else g.mixer.playSong(level.song, level.songOffset + world.time, true);
        }
    }

    private void exit() {
        g.mixer.stopMusic(0.2f);
        if (returnTo != null) g.setScreen(returnTo);
        else if (mode == MODE_CUSTOM) g.setScreen(new CreateScreen(g));
        else g.setScreen(new LevelSelectScreen(g, level.key));
    }

    // ------------------------------------------------------------------ frame
    @Override
    public void frame(float dt) {
        long now = g.nanoTime();
        if (!paused) {
            if (state == PLAYING) simulate(now);
            else {
                interp = 1f;
                stateT += dt;
                if (state == DEAD && stateT > 1.0f) restartNow();
                if (state == COMPLETE) {
                    // let the player fly a little and keep effects alive
                    if (stateT > 2.0f && g.mixer.isPlaying(level.song)) g.mixer.stopMusic(1.0f);
                }
            }
            fx.update(dt);
            cam.setScreen(g.width, g.height);
            if (state != COMPLETE) cam.update(world, interp, dt);
            else cam.updateShake(dt);
            cam.shake = Math.max(cam.shake, world.shake);
            sessionTime += state == PLAYING ? dt : 0;
            flash = Math.max(0, flash - dt * 2.5f);
            // wave trail points
            if (state == PLAYING) {
                Player p = world.p1;
                if (p.mode == Objs.WAVE) g.playerRenderer.addTrailPoint(0, p.x, p.y);
                if (world.p2 != null && world.dual && world.p2.mode == Objs.WAVE) g.playerRenderer.addTrailPoint(1, world.p2.x, world.p2.y);
            }
            // practice auto checkpoints
            if (practice && state == PLAYING && g.save.autoCheckpoints() && !level.platformer) {
                autoCpTimer += dt;
                Player p = world.p1;
                boolean safe = p.grounded || p.mode == Objs.SHIP || p.mode == Objs.WAVE || p.mode == Objs.UFO || p.mode == Objs.SWING;
                if (autoCpTimer > 2.5f && safe && world.time > 0.5f) {
                    autoCpTimer = 0;
                    addCheckpoint(false);
                }
            }
        }
        render(dt);
    }

    private void simulate(long now) {
        if (now - simNanos > 100_000_000L) simNanos = now - 100_000_000L; // hiccup guard
        int ticks = 0;
        while (simNanos + TICK_NS <= now && ticks < 40) {
            long tickEnd = simNanos + TICK_NS;
            for (int i = 0; i < events.size(); ) {
                long[] e = events.get(i);
                if (e[0] <= tickEnd) {
                    applyEvent(e);
                    events.remove(i);
                } else i++;
            }
            world.tick();
            simNanos = tickEnd;
            ticks++;
            if (state != PLAYING) break;
        }
        // apply any remaining events that are in the past (released etc.)
        interp = Math.min(1f, (now - simNanos) / (float) TICK_NS);
        if (state != PLAYING) interp = 1f;
    }

    private void addCheckpoint(boolean manual) {
        if (world.dead) return;
        World.Snapshot s = world.snapshot();
        checkpoints.add(s);
        progress.addStat(Progress.S_CHECKPOINTS, 1);
        if (manual) g.sfx(Sfx.CHECKPOINT);
    }

    // ------------------------------------------------------------------ rendering
    private void render(float dt) {
        Batch b = g.batch;
        world.computeRenderColors();
        SongPlayer sp = g.mixer.player(level.song);
        float musicT = level.songOffset + world.time;
        float pulse = state == PLAYING ? sp.kickPulse(musicT) * (0.6f + 0.4f * sp.intensity(musicT)) : 0;
        int bg = world.chRender[Channels.BG];
        g.background.draw(b, level.bgStyle, bg, cam.x, cam.y - 5, world.time, pulse, g.width, g.height);
        cam.apply(b);
        wr.glowAmount = 1f;
        wr.draw(b, world, cam, world.time, pulse);
        g.background.drawGround(b, level.groundStyle, world.chRender[Channels.GROUND], world.chRender[Channels.LINE],
                cam.left(), cam.right(), world.floorY, world.ceilY, world.bounded, cam.bottom(), cam.top(), pulse, 1f);
        // practice checkpoint markers
        if (practice) {
            for (World.Snapshot s : checkpoints) {
                b.setColor(0xff4cff6a, 0.9f);
                b.drawCentered(b.atlas.get("p_diamond"), s.x, s.y, 0.5f, 0.7f, 0);
            }
        }
        // attempt text (world space)
        // players
        if (state != COMPLETE || stateT < 0.15f) {
            for (Player p : world.players()) {
                if (p.dead) continue;
                g.playerRenderer.draw(b, p, interp, state == PLAYING ? fx : null, dt, world.dual);
            }
        }
        fx.draw(b);
        // screen-space overlays
        ui.begin();
        wr.drawTexts(b, g.font, world, cam, ui.scale);
        drawAttemptText();
        if (flash > 0) {
            b.setColor(0xffffffff, flash * 0.5f);
            b.rect(0, 0, ui.W, Ui.H);
        }
        drawHud();
        if (paused) drawPause();
        if (state == COMPLETE && stateT > 1.1f) drawComplete();
    }

    private void drawAttemptText() {
        float sx = cam.toScreenX(attemptTextX) / ui.scale;
        if (sx < -400 || sx > ui.W + 400) return;
        float sy = cam.toScreenY(world.floorY + 5.2f) / ui.scale;
        String s = practice ? "Practice" : (mode == MODE_PLAYTEST ? "Playtest" : "Attempt " + attempt);
        ui.textGlow(s, sx, sy, 64, Ui.ACCENT, Font.CENTER);
    }

    private void drawHud() {
        float W = ui.W;
        // progress bar
        if (!level.platformer && g.save.progressBar()) {
            float bw = Math.min(520, W * 0.45f);
            float pct = world.progress();
            ui.progressBar(W / 2 - bw / 2, 16, bw, 20, pct, practice ? Ui.GOOD : Ui.ACCENT);
            if (g.save.showPercent()) ui.textOutlined((int) (pct * 100) + "%", W / 2 + bw / 2 + 14, 10, 28, 0xffffffff, Font.LEFT);
        } else if (level.platformer) {
            ui.textOutlined(formatTime(world.time), W / 2, 12, 34, 0xffffffff, Font.CENTER);
        }
        // coins collected this attempt
        int coins = world.coinTotal;
        for (int i = 0; i < coins; i++) {
            boolean got = world.coinCollected(i);
            g.batch.setColor(got ? 0xffffd65a : 0x55ffffff, 1f);
            g.batch.drawCentered(g.batch.atlas.get("coin"), 30 + i * 40, 30, 32, 32, 0);
        }
        // pause button
        if (!paused && state != COMPLETE) {
            if (ui.button("pause", W - 96, 12, 84, 84, null, "ic_pause", 0xff8899cc)) {
                paused = true;
                pauseGame();
                g.sfx(Sfx.CLICK);
            }
        }
        // practice controls
        if (practice && !paused && state != COMPLETE) {
            float bx = level.platformer ? W - 390 : 20;
            if (ui.button("cp_add", bx, Ui.H - 120, 110, 100, null, "ic_diamond", Ui.GOOD)) addCheckpoint(true);
            if (ui.button("cp_del", bx + 124, Ui.H - 120, 110, 100, null, "ic_x", Ui.BAD)) {
                if (!checkpoints.isEmpty()) checkpoints.remove(checkpoints.size() - 1);
                g.sfx(Sfx.DELETE);
            }
        }
        // platformer controls
        if (level.platformer && !paused && state != COMPLETE) {
            float bs = 150;
            float y = Ui.H - bs - 16;
            drawPad("ic_left", 20, y, bs, leftHeld);
            drawPad("ic_right", 20 + bs * 1.2f - 10, y, bs, rightHeld);
            drawPad("ic_up", W - bs - 20, y, bs, world.p1.holding);
        }
        if (world.dual && level.twoPlayer && state == PLAYING && world.time < 1e9f) {
            ui.text("P2", 40, Ui.H / 2, 26, 0x66ffffff, Font.LEFT);
            ui.text("P1", W - 40, Ui.H / 2, 26, 0x66ffffff, Font.RIGHT);
        }
    }

    private void drawPad(String icon, float x, float y, float s, boolean held) {
        ui.panel(x, y, s, s, held ? 0x803ae8ff : 0x40101830, held ? Ui.ACCENT : 0x80aabbdd, 30);
        ui.icon(icon, x + s / 2, y + s / 2, s * 0.5f, 0xddffffff);
    }

    private static String formatTime(float t) {
        int m = (int) (t / 60);
        float s = t - m * 60;
        String ss = String.format(java.util.Locale.US, "%05.2f", s);
        return m + ":" + ss;
    }

    private void drawPause() {
        float W = ui.W;
        ui.dim(0.6f);
        float pw = Math.min(900, W - 80), ph = 560;
        float px = W / 2 - pw / 2, py = Ui.H / 2 - ph / 2;
        ui.panel(px, py, pw, ph, 0xf00c1226, Ui.ACCENT, 30);
        ui.textGlow(level.name, W / 2, py + 26, 52, Ui.ACCENT, Font.CENTER);
        if (mode != MODE_PLAYTEST && !level.platformer) {
            float bw = pw - 220;
            ui.text("Normal", px + 40, py + 104, 24, Ui.DIM, Font.LEFT);
            ui.progressBar(px + 160, py + 106, bw - 40, 24, save.best(level.key) / 100f, Ui.ACCENT);
            ui.text(save.best(level.key) + "%", px + pw - 40, py + 104, 24, 0xffffffff, Font.RIGHT);
            ui.text("Practice", px + 40, py + 146, 24, Ui.DIM, Font.LEFT);
            ui.progressBar(px + 160, py + 148, bw - 40, 24, save.practiceBest(level.key) / 100f, Ui.GOOD);
            ui.text(save.practiceBest(level.key) + "%", px + pw - 40, py + 146, 24, 0xffffffff, Font.RIGHT);
        }
        float by = py + 200;
        float bs = 130;
        float gap = 34;
        int count = 4;
        float total = count * bs + (count - 1) * gap;
        float bx = W / 2 - total / 2;
        if (ui.roundButton("p_resume", bx + bs / 2, by + bs / 2, bs / 2, "ic_play", Ui.GOOD)) {
            g.sfx(Sfx.CLICK);
            resumeGame();
        }
        ui.text("Resume", bx + bs / 2, by + bs + 8, 22, Ui.DIM, Font.CENTER);
        bx += bs + gap;
        if (ui.roundButton("p_restart", bx + bs / 2, by + bs / 2, bs / 2, "ic_retry", Ui.WARN)) {
            g.sfx(Sfx.CLICK);
            paused = false;
            if (practice) checkpoints.clear();
            objectCheckpoint = null;
            restartNow();
        }
        ui.text("Restart", bx + bs / 2, by + bs + 8, 22, Ui.DIM, Font.CENTER);
        bx += bs + gap;
        if (ui.roundButton("p_practice", bx + bs / 2, by + bs / 2, bs / 2, "ic_diamond", practice ? Ui.BAD : Ui.GOOD)) {
            g.sfx(Sfx.CLICK);
            practice = !practice;
            checkpoints.clear();
            objectCheckpoint = null;
            paused = false;
            restartNow();
        }
        ui.text(practice ? "Normal" : "Practice", bx + bs / 2, by + bs + 8, 22, Ui.DIM, Font.CENTER);
        bx += bs + gap;
        if (ui.roundButton("p_exit", bx + bs / 2, by + bs / 2, bs / 2, mode == MODE_PLAYTEST ? "ic_edit" : "ic_menu", Ui.ACCENT2)) {
            g.sfx(Sfx.BACK);
            exit();
        }
        ui.text(mode == MODE_PLAYTEST ? "Editor" : "Exit", bx + bs / 2, by + bs + 8, 22, Ui.DIM, Font.CENTER);
        // volume sliders
        float sy = py + ph - 120;
        float sw = (pw - 120) / 2;
        float mv = ui.slider("p_music", px + 40, sy, sw, 80, "Music", g.save.musicVolume(), (int) (g.save.musicVolume() * 100) + "%");
        if (mv != g.save.musicVolume()) { g.save.setF("set.music", mv); g.applySettings(); }
        float sv = ui.slider("p_sfx", px + 80 + sw, sy, sw, 80, "Sound FX", g.save.sfxVolume(), (int) (g.save.sfxVolume() * 100) + "%");
        if (sv != g.save.sfxVolume()) { g.save.setF("set.sfx", sv); g.applySettings(); }
    }

    private void drawComplete() {
        float W = ui.W;
        float a = Math.min(1, (stateT - 1.1f) * 3);
        ui.dim(0.55f * a);
        float pw = Math.min(860, W - 80), ph = 540;
        float px = W / 2 - pw / 2, py = Ui.H / 2 - ph / 2 + (1 - a) * 60;
        ui.panel(px, py, pw, ph, 0xf00c1226, Ui.GOOD, 30);
        String title = practice ? "PRACTICE COMPLETE!" : "LEVEL COMPLETE!";
        ui.textGlow(title, W / 2, py + 28, 60, Ui.GOOD, Font.CENTER);
        ui.text(level.name, W / 2, py + 104, 30, Ui.DIM, Font.CENTER);
        float ly = py + 160;
        String l1 = "Attempts: " + attempt + "     Jumps: " + sessionJumps;
        String l2 = "Time: " + formatTime(levelTimeAtComplete);
        ui.text(l1, W / 2, ly, 30, 0xffffffff, Font.CENTER);
        ui.text(l2, W / 2, ly + 44, 30, 0xffffffff, Font.CENTER);
        // coins
        int coinCount = world.coinTotal;
        if (coinCount > 0) {
            float cx = W / 2 - (coinCount - 1) * 40;
            for (int i = 0; i < coinCount; i++) {
                boolean got = (coinsThisRun & (1 << i)) != 0;
                g.batch.setColor(got ? 0xffffd65a : 0x40ffffff, 1f);
                g.batch.drawCentered(g.batch.atlas.get("coin"), cx + i * 80, ly + 130, 64, 64, 0);
            }
            if (practice) ui.text("Coins only count in normal mode", W / 2, ly + 172, 22, Ui.DIM, Font.CENTER);
            else if (newCoins) ui.text("New coins collected!", W / 2, ly + 172, 24, Ui.WARN, Font.CENTER);
        }
        if (completeStars > 0) {
            ui.icon("ic_star", W / 2 - 60, ly + 230, 48, Ui.WARN);
            ui.text("+" + completeStars + " stars", W / 2 - 24, ly + 212, 34, Ui.WARN, Font.LEFT);
        }
        float by = py + ph - 120;
        if (ui.button("c_replay", W / 2 - 280, by, 250, 90, "Replay", "ic_retry", Ui.ACCENT)) {
            g.sfx(Sfx.CLICK);
            checkpoints.clear();
            objectCheckpoint = null;
            completeStars = 0;
            newCoins = false;
            restartNow();
        }
        if (ui.button("c_menu", W / 2 + 30, by, 250, 90, mode == MODE_PLAYTEST ? "Editor" : "Menu", mode == MODE_PLAYTEST ? "ic_edit" : "ic_menu", Ui.ACCENT2)) {
            g.sfx(Sfx.BACK);
            exit();
        }
    }

    /** For tests: direct access. */
    public World world() { return world; }
}
