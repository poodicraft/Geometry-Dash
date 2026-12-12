package com.pulsevector.core.screens;

import com.pulsevector.core.Game;
import com.pulsevector.core.Platform;
import com.pulsevector.core.Screen;
import com.pulsevector.core.audio.Sfx;
import com.pulsevector.core.audio.SongPlayer;
import com.pulsevector.core.audio.Songs;
import com.pulsevector.core.game.Channels;
import com.pulsevector.core.game.Ease;
import com.pulsevector.core.game.Level;
import com.pulsevector.core.game.LevelIO;
import com.pulsevector.core.game.LevelObject;
import com.pulsevector.core.game.ObjDef;
import com.pulsevector.core.game.Objs;
import com.pulsevector.core.game.World;
import com.pulsevector.core.gfx.Batch;
import com.pulsevector.core.gfx.Col;
import com.pulsevector.core.gfx.Font;
import com.pulsevector.core.gfx.RenderBackend;
import com.pulsevector.core.render.Background;
import com.pulsevector.core.render.Camera;
import com.pulsevector.core.render.WorldRenderer;
import com.pulsevector.core.save.Progress;
import com.pulsevector.core.ui.Ui;

import java.util.ArrayList;

/** Full level editor. */
public final class EditorScreen extends Screen {
    private final Level level;
    private World world;
    private boolean dirty = true;
    private final Camera cam = new Camera();
    private final WorldRenderer wr = new WorldRenderer();
    private float camX = 8, camY = 4, zoom = 1.25f;

    private static final int BUILD = 0, EDIT = 1, DELETE = 2;
    private int mode = BUILD;
    private int category = 0;
    private int selectedId = 1;
    private final ArrayList<LevelObject> selection = new ArrayList<LevelObject>();
    private boolean swipe;
    private boolean showGrid = true, showBeats = true;
    private boolean bigNudge = true;
    private int groupValue = 1;

    private final ArrayList<String> undo = new ArrayList<String>(), redo = new ArrayList<String>();
    private boolean unsaved;

    // overlays
    private static final int OV_NONE = 0, OV_SETTINGS = 1, OV_PROPS = 2, OV_EXIT = 3, OV_HELP = 4;
    private int overlay = OV_NONE;
    private int settingsTab = 0;
    private int colorChannel = Channels.BG;
    private int pickerChannelTarget = -1;

    // touch
    private final float[] tx = new float[16], ty = new float[16], tsx = new float[16], tsy = new float[16];
    private final boolean[] tDown = new boolean[16], tCanvas = new boolean[16];
    private int canvasTouches;
    private boolean moved, movingSelection, rectSelecting, pinching;
    private float pinchDist, pinchZoom, pinchCx, pinchCy, panStartX, panStartY;
    private float lastPaintX = 1e9f, lastPaintY = 1e9f;
    private float moveAccX, moveAccY;
    private boolean previewing;
    private float paletteScroll;
    private String toastMsg;
    private float toastT;

    private static final float TOP = 96, PANEL_H = 214;

    public EditorScreen(Game g, Level level) {
        super(g);
        this.level = level;
        wr.init(g.batch);
        wr.editorMode = true;
    }

    @Override
    public boolean ownBackground() { return true; }

    @Override
    public void show() {
        g.mixer.stopMusic(0.2f);
        previewing = false;
        dirty = true;
    }

    @Override
    public void hide() {
        if (previewing) g.mixer.stopMusic(0.1f);
    }

    @Override
    public void pause() {
        save();
    }

    @Override
    public void back() {
        if (overlay != OV_NONE) { overlay = OV_NONE; return; }
        overlay = OV_EXIT;
    }

    private void save() {
        g.library.saveCustom(level);
        unsaved = false;
    }

    private void toast(String s) {
        toastMsg = s;
        toastT = 2f;
    }

    // ------------------------------------------------------------------ undo
    private void checkpoint() {
        undo.add(LevelIO.write(level));
        if (undo.size() > 60) undo.remove(0);
        redo.clear();
        unsaved = true;
        dirty = true;
    }

    private void doUndo() {
        if (undo.isEmpty()) return;
        redo.add(LevelIO.write(level));
        Level l = LevelIO.read(undo.remove(undo.size() - 1));
        level.assignFrom(l);
        selection.clear();
        dirty = true;
        unsaved = true;
    }

    private void doRedo() {
        if (redo.isEmpty()) return;
        undo.add(LevelIO.write(level));
        Level l = LevelIO.read(redo.remove(redo.size() - 1));
        level.assignFrom(l);
        selection.clear();
        dirty = true;
        unsaved = true;
    }

    // ------------------------------------------------------------------ coordinates
    private float canvasBottom() { return Ui.H - PANEL_H; }

    private void setupCam() {
        cam.zoom = zoom;
        cam.setScreen(g.width, g.height);
        cam.x = camX;
        cam.y = camY;
        cam.mirror = 0;
        cam.shake = 0;
    }

    private float wx(float uiX) { return cam.toWorldX(uiX * ui.scale); }
    private float wy(float uiY) { return cam.toWorldY(uiY * ui.scale); }

    private static int gridW(ObjDef d) { return Math.max(1, Math.round(d.w)); }
    private static int gridH(ObjDef d) {
        if (d.kind == ObjDef.PORTAL || d.kind == ObjDef.TELE_EXIT || d.kind == ObjDef.ENDGATE) return d.kind == ObjDef.ENDGATE ? 4 : (d.h >= 2.5f ? 3 : 2);
        return Math.max(1, Math.round(d.h));
    }

    private float snapX(ObjDef d, float x) {
        int gw = gridW(d);
        return (float) Math.floor(x - gw / 2f + 0.5f) + gw / 2f;
    }

    private float snapY(ObjDef d, float y) {
        int gh = gridH(d);
        return (float) Math.floor(y - gh / 2f + 0.5f) + gh / 2f;
    }

    // ------------------------------------------------------------------ editing ops
    private LevelObject objectAt(float x, float y) {
        LevelObject best = null;
        float bestArea = Float.MAX_VALUE;
        for (int i = level.objects.size() - 1; i >= 0; i--) {
            LevelObject o = level.objects.get(i);
            ObjDef d = o.def();
            float w = Math.max(0.6f, (d.kind == ObjDef.TRIGGER ? 0.9f : d.w) * Math.abs(o.scale));
            float h = Math.max(0.6f, (d.kind == ObjDef.TRIGGER ? 0.9f : d.h) * Math.abs(o.scale));
            float r = ((o.rot % 180) + 180) % 180;
            if (Math.abs(r - 90) < 1) { float t = w; w = h; h = t; }
            if (Math.abs(o.x - x) <= w / 2 && Math.abs(o.y - y) <= h / 2) {
                float area = w * h;
                if (area < bestArea) { best = o; bestArea = area; }
            }
        }
        return best;
    }

    private void place(float x, float y) {
        ObjDef d = Objs.get(selectedId);
        if (d == null) return;
        float sx = snapX(d, x), sy = snapY(d, y);
        if (sy < 0 && d.kind != ObjDef.TRIGGER) return;
        for (LevelObject o : level.objects) if (o.id == selectedId && o.x == sx && o.y == sy) return;
        checkpoint();
        LevelObject o = new LevelObject(selectedId, sx, sy);
        if (d.kind == ObjDef.TRIGGER) {
            o.tg = groupValue;
            if (d.sub == Objs.T_COLOR) { o.tch = Channels.BG; o.color = 0xff6a2a8a; o.dur = 0.5f; }
            if (d.sub == Objs.T_PULSE) { o.tch = Channels.BG; o.color = 0xffffffff; }
            if (d.sub == Objs.T_MOVE) { o.dy = 2; }
            if (d.sub == Objs.T_ROTATE) { o.deg = 90; }
            if (d.sub == Objs.T_ALPHA) { o.opacity = 0f; }
            if (d.sub == Objs.T_TOGGLE) { o.on = false; }
        }
        if (d.kind == ObjDef.STARTPOS) { o.mode = level.startMode; o.speed = level.startSpeed; }
        if (d.kind == ObjDef.TEXT) o.text = "Text";
        if ((d.kind == ObjDef.PORTAL && d.sub == Objs.P_TELEPORT) || (d.kind == ObjDef.ORB && d.sub == Objs.O_TRIGGER)) o.tg = groupValue;
        if (d.kind == ObjDef.TELE_EXIT) o.addGroup(groupValue);
        level.objects.add(o);
        g.progress.addStat(Progress.S_PLACED, 1);
        g.sfx(Sfx.PLACE);
        if (d.kind == ObjDef.TRIGGER || d.kind == ObjDef.STARTPOS || d.kind == ObjDef.TEXT) {
            selection.clear();
            selection.add(o);
        }
    }

    private void deleteObj(LevelObject o) {
        checkpoint();
        level.objects.remove(o);
        selection.remove(o);
        g.sfx(Sfx.DELETE);
    }

    private void transformSelection(int op, float a, float b) {
        if (selection.isEmpty()) return;
        checkpoint();
        float cx = 0, cy = 0;
        for (LevelObject o : selection) { cx += o.x; cy += o.y; }
        cx /= selection.size();
        cy /= selection.size();
        cx = Math.round(cx * 2) / 2f;
        cy = Math.round(cy * 2) / 2f;
        for (LevelObject o : selection) {
            switch (op) {
                case 0: o.x += a; o.y += b; break;
                case 1: { // rotate by a degrees around group center
                    double r = Math.toRadians(a);
                    float rx = o.x - cx, ry = o.y - cy;
                    float cs = (float) Math.cos(r), sn = (float) Math.sin(r);
                    if (selection.size() > 1) {
                        o.x = cx + rx * cs + ry * sn;
                        o.y = cy - rx * sn + ry * cs;
                        o.x = Math.round(o.x * 100) / 100f;
                        o.y = Math.round(o.y * 100) / 100f;
                    }
                    o.rot = ((o.rot + a) % 360 + 360) % 360;
                    break;
                }
                case 2: o.flipX = !o.flipX; if (selection.size() > 1) o.x = 2 * cx - o.x; break;
                case 3: o.flipY = !o.flipY; if (selection.size() > 1) o.y = 2 * cy - o.y; break;
                case 4: o.scale = Math.max(0.25f, Math.min(4f, Math.round((o.scale + a) * 100) / 100f)); break;
                case 5: o.z = Math.max(-20, Math.min(20, o.z + (int) a)); break;
                default: break;
            }
        }
        dirty = true;
    }

    private void duplicateSelection() {
        if (selection.isEmpty()) return;
        checkpoint();
        float minX = Float.MAX_VALUE, maxX = -Float.MAX_VALUE;
        for (LevelObject o : selection) { minX = Math.min(minX, o.x); maxX = Math.max(maxX, o.x); }
        float off = (float) Math.ceil(maxX - minX + 1);
        ArrayList<LevelObject> copies = new ArrayList<LevelObject>();
        for (LevelObject o : selection) {
            LevelObject c = o.copy();
            c.x += off;
            copies.add(c);
        }
        level.objects.addAll(copies);
        selection.clear();
        selection.addAll(copies);
        g.progress.addStat(Progress.S_PLACED, copies.size());
        dirty = true;
    }

    private int nextFreeGroup() {
        boolean[] used = new boolean[World.MAX_GROUP];
        for (LevelObject o : level.objects) {
            for (int gid : o.groups) if (gid > 0 && gid < used.length) used[gid] = true;
            if (o.tg > 0 && o.tg < used.length) used[o.tg] = true;
        }
        for (int i = 1; i < used.length; i++) if (!used[i]) return i;
        return 1;
    }

    // ------------------------------------------------------------------ touch
    private boolean inCanvas(float x, float y) {
        return y > TOP && y < canvasBottom() && overlay == OV_NONE;
    }

    @Override
    public boolean touch(int action, int p, float x, float y, long t) {
        if (p < 0 || p >= 16) return false;
        if (action == DOWN) {
            tDown[p] = true;
            tx[p] = tsx[p] = x;
            ty[p] = tsy[p] = y;
            tCanvas[p] = inCanvas(x, y);
            if (!tCanvas[p]) return false;
            canvasTouches++;
            if (canvasTouches == 1) {
                moved = false;
                movingSelection = false;
                rectSelecting = false;
                pinching = false;
                panStartX = camX;
                panStartY = camY;
                setupCam();
                float wxp = wx(x), wyp = wy(y);
                if (mode == EDIT && !swipe) {
                    LevelObject o = objectAt(wxp, wyp);
                    if (o != null && selection.contains(o)) {
                        movingSelection = true;
                        moveAccX = moveAccY = 0;
                        checkpoint();
                    }
                }
                if (mode == EDIT && swipe) rectSelecting = true;
                if (mode == BUILD && swipe) {
                    lastPaintX = lastPaintY = 1e9f;
                    paint(wxp, wyp);
                }
            } else if (canvasTouches == 2) {
                startPinch();
            }
            return true;
        }
        if (action == MOVE) {
            if (!tDown[p]) return false;
            float dx = x - tx[p], dy = y - ty[p];
            tx[p] = x;
            ty[p] = y;
            if (!tCanvas[p]) return false;
            if (Math.abs(x - tsx[p]) > 14 || Math.abs(y - tsy[p]) > 14) moved = true;
            if (pinching) { updatePinch(); return true; }
            setupCam();
            float ppb = cam.scale / ui.scale;
            if (movingSelection) {
                moveAccX += dx / ppb;
                moveAccY -= dy / ppb;
                float step = g.save.getB("ed.freeMove", false) ? 0.1f : 1f;
                float mx = (int) (moveAccX / step) * step, my = (int) (moveAccY / step) * step;
                if (mx != 0 || my != 0) {
                    for (LevelObject o : selection) { o.x += mx; o.y += my; }
                    moveAccX -= mx;
                    moveAccY -= my;
                    dirty = true;
                    unsaved = true;
                }
            } else if (rectSelecting) {
                // drawn in frame
            } else if (mode == BUILD && swipe) {
                paint(wx(x), wy(y));
            } else if (moved) {
                camX -= dx / ppb;
                camY += dy / ppb;
                clampCam();
            }
            return true;
        }
        if (action == UP || action == CANCEL) {
            if (!tDown[p]) return false;
            tDown[p] = false;
            if (!tCanvas[p]) return false;
            canvasTouches = Math.max(0, canvasTouches - 1);
            if (pinching) {
                if (canvasTouches == 0) pinching = false;
                return true;
            }
            setupCam();
            if (rectSelecting) {
                float x0 = Math.min(wx(tsx[p]), wx(x)), x1 = Math.max(wx(tsx[p]), wx(x));
                float y0 = Math.min(wy(tsy[p]), wy(y)), y1 = Math.max(wy(tsy[p]), wy(y));
                if (!moved) {
                    LevelObject o = objectAt(wx(x), wy(y));
                    if (o != null) { if (selection.contains(o)) selection.remove(o); else selection.add(o); }
                } else {
                    for (LevelObject o : level.objects) {
                        if (o.x >= x0 && o.x <= x1 && o.y >= y0 && o.y <= y1 && !selection.contains(o)) selection.add(o);
                    }
                }
                rectSelecting = false;
                return true;
            }
            if (movingSelection) {
                movingSelection = false;
                if (!moved && undo.size() > 0) undo.remove(undo.size() - 1);
                return true;
            }
            if (!moved && action == UP) tap(wx(x), wy(y));
            return true;
        }
        return false;
    }

    private void paint(float x, float y) {
        ObjDef d = Objs.get(selectedId);
        if (d == null) return;
        float sx = snapX(d, x), sy = snapY(d, y);
        if (sx == lastPaintX && sy == lastPaintY) return;
        lastPaintX = sx;
        lastPaintY = sy;
        place(x, y);
    }

    private void tap(float x, float y) {
        if (mode == BUILD) {
            if (!swipe) place(x, y);
        } else if (mode == EDIT) {
            LevelObject o = objectAt(x, y);
            if (o == null) selection.clear();
            else {
                selection.clear();
                selection.add(o);
                g.sfx(Sfx.CLICK);
            }
        } else {
            LevelObject o = objectAt(x, y);
            if (o != null) deleteObj(o);
        }
    }

    private void startPinch() {
        int a = -1, b = -1;
        for (int i = 0; i < 16; i++) if (tDown[i] && tCanvas[i]) { if (a < 0) a = i; else if (b < 0) b = i; }
        if (b < 0) return;
        pinching = true;
        if (movingSelection) { movingSelection = false; }
        rectSelecting = false;
        pinchDist = (float) Math.hypot(tx[a] - tx[b], ty[a] - ty[b]);
        pinchZoom = zoom;
        pinchCx = (tx[a] + tx[b]) / 2;
        pinchCy = (ty[a] + ty[b]) / 2;
        panStartX = camX;
        panStartY = camY;
    }

    private void updatePinch() {
        int a = -1, b = -1;
        for (int i = 0; i < 16; i++) if (tDown[i] && tCanvas[i]) { if (a < 0) a = i; else if (b < 0) b = i; }
        if (b < 0) return;
        float d = (float) Math.hypot(tx[a] - tx[b], ty[a] - ty[b]);
        if (pinchDist > 10) {
            zoom = Math.max(0.35f, Math.min(4f, pinchZoom * pinchDist / d));
        }
        float cx = (tx[a] + tx[b]) / 2, cy = (ty[a] + ty[b]) / 2;
        setupCam();
        float ppb = cam.scale / ui.scale;
        camX = panStartX - (cx - pinchCx) / ppb;
        camY = panStartY + (cy - pinchCy) / ppb;
        clampCam();
    }

    private void clampCam() {
        camX = Math.max(-10, Math.min(5000, camX));
        camY = Math.max(-2, Math.min(200, camY));
    }

    // ------------------------------------------------------------------ frame
    @Override
    public void frame(float dt) {
        Batch b = g.batch;
        if (dirty) {
            world = new World(level);
            world.resetForEditor();
            dirty = false;
        }
        setupCam();
        // background
        int bg = level.colors[Channels.BG];
        SongPlayer sp = g.mixer.current();
        float pulse = previewing && sp != null ? sp.kickPulse(g.mixer.musicTime()) : 0;
        g.background.draw(b, level.bgStyle, bg, camX, camY - 5, g.menuTime, pulse, g.width, g.height);
        cam.apply(b);
        float left = cam.left(), right = cam.right(), bottom = cam.bottom(), top = cam.top();
        // grid
        if (showGrid && cam.scale / ui.scale > 14) {
            b.setColor(0xffffffff, 0.08f);
            float lw = 1.5f / cam.scale;
            for (float x = (float) Math.floor(left); x <= right; x += 1) b.rect(x - lw / 2, Math.max(0, bottom), lw, top - Math.max(0, bottom));
            for (float y = Math.max(0, (float) Math.floor(bottom)); y <= top; y += 1) b.rect(left, y - lw / 2, right - left, lw);
        }
        // beat lines
        if (showBeats) drawBeatLines(b, left, right, bottom, top);
        g.background.drawGround(b, level.groundStyle, level.colors[Channels.GROUND], level.colors[Channels.LINE], left, right, 0, 1e9f, false, bottom, top, 0, 1f);
        wr.draw(b, world, cam, g.menuTime, pulse);
        drawEditorObjects(b);
        // music preview line
        if (previewing) {
            float t = g.mixer.musicTime() - level.songOffset;
            float x = level.xAtTime(t);
            b.setColor(Ui.GOOD, 0.9f);
            b.rect(x - 0.04f, bottom, 0.08f, top - bottom);
        }
        // start line
        b.setColor(Ui.GOOD, 0.4f);
        b.rect(-0.03f, 0, 0.06f, top);
        ui.begin();
        drawTriggerLabels();
        if (rectSelecting) {
            for (int i = 0; i < 16; i++) if (tDown[i] && tCanvas[i]) {
                float x0 = Math.min(tsx[i], tx[i]), y0 = Math.min(tsy[i], ty[i]);
                float w = Math.abs(tx[i] - tsx[i]), h = Math.abs(ty[i] - tsy[i]);
                ui.rect(x0, y0, w, h, 0x303ae8ff);
                b.setColor(Ui.ACCENT, 1f);
                b.rectOutline(x0, y0, w, h, 2);
            }
        }
        drawTopBar();
        drawPanel(dt);
        if (overlay == OV_SETTINGS) drawSettings();
        else if (overlay == OV_PROPS) drawProps();
        else if (overlay == OV_EXIT) drawExit();
        else if (overlay == OV_HELP) drawHelp();
        if (toastT > 0) {
            toastT -= dt;
            float w = g.font.width(toastMsg, 28) + 60;
            ui.panel(ui.W / 2 - w / 2, TOP + 10, w, 60, 0xf0101830, Ui.ACCENT, 18);
            ui.text(toastMsg, ui.W / 2, TOP + 24, 28, 0xffffffff, Font.CENTER);
        }
    }

    private void drawBeatLines(Batch b, float left, float right, float bottom, float top) {
        float bpm = Songs.get(level.song).bpm;
        float beatSec = 60f / bpm;
        float t0 = level.timeAtX(Math.max(0, left)) + level.songOffset;
        float t1 = level.timeAtX(Math.max(0, right)) + level.songOffset;
        int k0 = (int) Math.floor(t0 / beatSec), k1 = (int) Math.ceil(t1 / beatSec);
        if (k1 - k0 > 400) return;
        for (int k = Math.max(0, k0); k <= k1; k++) {
            float lt = k * beatSec - level.songOffset;
            if (lt < 0) continue;
            float x = level.xAtTime(lt);
            boolean bar = k % 4 == 0;
            b.setColor(bar ? 0xffffd23a : 0xffffd23a, bar ? 0.35f : 0.14f);
            float w = (bar ? 3f : 1.5f) / cam.scale;
            b.rect(x - w / 2, Math.max(0, bottom), w, top - Math.max(0, bottom));
        }
    }

    private void drawEditorObjects(Batch b) {
        // triggers, start positions, text placeholders and selection
        for (LevelObject o : level.objects) {
            ObjDef d = o.def();
            if (o.x < cam.left() - 2 || o.x > cam.right() + 2) continue;
            if (d.kind == ObjDef.TRIGGER) {
                b.setColor(Col.mul(d.editorColor, 0.35f), 0.9f);
                b.drawCentered(b.atlas.get("circle"), o.x, o.y, 0.9f, 0.9f, 0);
                b.setColor(d.editorColor, 1f);
                b.drawCentered(b.atlas.get("ring_thick"), o.x, o.y, 0.9f, 0.9f, 0);
                if (o.touch) {
                    b.setColor(d.editorColor, 0.25f);
                    b.rect(o.x - 0.5f, o.y - 0.5f, 1, 1);
                }
                if (selection.contains(o) && !o.spawn && !o.touch) {
                    b.setColor(d.editorColor, 0.3f);
                    b.rect(o.x - 0.02f, 0, 0.04f, cam.top());
                }
            } else if (d.kind == ObjDef.STARTPOS) {
                b.setColor(0xff3ae8ff, 1f);
                b.drawCentered(b.atlas.get("ic_play"), o.x, o.y, 0.8f, 0.8f, 0);
                b.setColor(0xff3ae8ff, 0.5f);
                b.rectOutline(o.x - 0.5f, o.y - 0.5f, 1, 1, 0.05f);
            } else if (d.kind == ObjDef.TEXT) {
                b.setColor(0xffffffff, 0.2f);
                b.rectOutline(o.x - 0.5f, o.y - 0.5f, 1, 1, 0.04f);
            }
            // teleport links
            if ((d.kind == ObjDef.PORTAL && d.sub == Objs.P_TELEPORT) && o.tg > 0) {
                for (LevelObject t : level.objects) {
                    if (t.hasGroup(o.tg) && t != o) {
                        b.setColor(0xffffa23a, 0.6f);
                        b.line(o.x, o.y, t.x, t.y, 0.08f);
                        break;
                    }
                }
            }
        }
        b.setBlend(RenderBackend.BLEND_NORMAL);
        for (LevelObject o : selection) {
            ObjDef d = o.def();
            float w = Math.max(0.6f, (d.kind == ObjDef.TRIGGER ? 0.9f : d.w) * Math.abs(o.scale));
            float h = Math.max(0.6f, (d.kind == ObjDef.TRIGGER ? 0.9f : d.h) * Math.abs(o.scale));
            float r = ((o.rot % 180) + 180) % 180;
            if (Math.abs(r - 90) < 1) { float t = w; w = h; h = t; }
            b.setColor(0xff4cff6a, 0.25f);
            b.rect(o.x - w / 2, o.y - h / 2, w, h);
            b.setColor(0xff4cff6a, 1f);
            b.rectOutline(o.x - w / 2, o.y - h / 2, w, h, 0.06f);
        }
    }

    private void drawTriggerLabels() {
        if (cam.scale / ui.scale < 22) return;
        for (LevelObject o : level.objects) {
            ObjDef d = o.def();
            if (o.x < cam.left() - 2 || o.x > cam.right() + 2) continue;
            float sx = cam.toScreenX(o.x) / ui.scale, sy = cam.toScreenY(o.y) / ui.scale;
            if (sy < TOP || sy > canvasBottom()) continue;
            float size = Math.min(22, cam.scale / ui.scale * 0.24f);
            if (d.kind == ObjDef.TRIGGER) {
                ui.textOutlined(d.editorLabel, sx, sy - size * 0.6f, size, 0xffffffff, Font.CENTER);
                String tgt = d.sub == Objs.T_COLOR ? Channels.name(o.tch) : (d.sub == Objs.T_PULSE && !o.pulseGroup ? Channels.name(o.tch) : (d.sub == Objs.T_SHAKE ? "" : "G" + o.tg));
                if (tgt.length() > 0) ui.textOutlined(tgt, sx, sy + size * 0.5f, size * 0.85f, d.editorColor, Font.CENTER);
            } else if (o.groups.length > 0 && selection.contains(o)) {
                StringBuilder s = new StringBuilder();
                for (int gid : o.groups) { if (s.length() > 0) s.append(','); s.append(gid); }
                ui.textOutlined(s.toString(), sx, sy - size * 0.5f, size, 0xffffd23a, Font.CENTER);
            } else if ((d.kind == ObjDef.PORTAL && d.sub == Objs.P_TELEPORT) || (d.kind == ObjDef.ORB && d.sub == Objs.O_TRIGGER)) {
                ui.textOutlined("G" + o.tg, sx, sy + size, size, 0xffffa23a, Font.CENTER);
            } else if (d.kind == ObjDef.TEXT) {
                ui.textOutlined(o.text, sx, sy - size, size * 1.4f, level.colors[o.mainChannel()], Font.CENTER);
            }
        }
    }

    // ------------------------------------------------------------------ top bar
    private void drawTopBar() {
        float W = ui.W;
        ui.rect(0, 0, W, TOP, 0xd0080c1a);
        float bs = 80, y = 8, x = 10;
        if (ui.button("e_back", x, y, bs, bs, null, "ic_back", Ui.ACCENT)) back();
        x += bs + 8;
        if (ui.button("e_save", x, y, bs, bs, null, "ic_save", unsaved ? Ui.WARN : 0xff6a7490)) {
            save();
            toast("Saved");
            g.sfx(Sfx.CLICK);
        }
        x += bs + 8;
        if (ui.button("e_undo", x, y, bs, bs, null, "ic_undo", 0xffaab4d0, !undo.isEmpty())) doUndo();
        x += bs + 8;
        if (ui.button("e_redo", x, y, bs, bs, null, "ic_redo", 0xffaab4d0, !redo.isEmpty())) doRedo();
        x += bs + 8;
        if (ui.button("e_zo", x, y, bs, bs, null, "ic_zoomout", 0xffaab4d0)) zoom = Math.min(4f, zoom * 1.25f);
        x += bs + 8;
        if (ui.button("e_zi", x, y, bs, bs, null, "ic_zoomin", 0xffaab4d0)) zoom = Math.max(0.35f, zoom / 1.25f);
        x += bs + 8;
        if (ui.button("e_grid", x, y, bs, bs, null, "ic_grid", showGrid ? Ui.ACCENT : 0xff505a70)) showGrid = !showGrid;
        x += bs + 8;
        if (ui.button("e_beat", x, y, bs, bs, null, "ic_music", showBeats ? Ui.WARN : 0xff505a70)) showBeats = !showBeats;
        x += bs + 8;
        if (ui.button("e_swipe", x, y, bs, bs, null, "ic_select", swipe ? Ui.GOOD : 0xff505a70)) {
            swipe = !swipe;
            toast(swipe ? "Swipe: paint (build) / box select (edit)" : "Swipe off: drag to pan");
        }
        x += bs + 8;
        // right side
        float rx = W - 10 - bs;
        if (ui.button("e_settings", rx, y, bs, bs, null, "ic_gear", 0xffaab4d0)) { overlay = OV_SETTINGS; g.sfx(Sfx.CLICK); }
        rx -= bs + 8;
        if (ui.button("e_help", rx, y, bs, bs, null, "ic_info", 0xffaab4d0)) overlay = OV_HELP;
        rx -= 170 + 8;
        if (ui.button("e_play", rx, y, 170, bs, "Test", "ic_play", Ui.GOOD)) playtest();
        rx -= bs + 8;
        if (ui.button("e_preview", rx, y, bs, bs, null, previewing ? "ic_stop" : "ic_music", previewing ? Ui.BAD : Ui.ACCENT2)) {
            if (previewing) {
                g.mixer.stopMusic(0.1f);
                previewing = false;
            } else {
                float t = level.timeAtX(Math.max(0, cam.left() + 1)) + level.songOffset;
                g.mixer.playSong(level.song, t, true);
                previewing = true;
            }
        }
        if (rx < x) { /* narrow screens: overlap is tolerated */ }
    }

    private void playtest() {
        save();
        if (previewing) { g.mixer.stopMusic(0.1f); previewing = false; }
        int start = -1;
        if (selection.size() == 1 && selection.get(0).def().kind == ObjDef.STARTPOS) {
            start = level.objects.indexOf(selection.get(0));
        }
        g.progress.addStat(Progress.S_PLAYTESTS, 1);
        g.sfx(Sfx.CLICK);
        g.setScreen(new GameScreen(g, level.copy(), GameScreen.MODE_PLAYTEST, false, start, this));
    }

    // ------------------------------------------------------------------ bottom panel
    private void drawPanel(float dt) {
        float W = ui.W;
        float py = canvasBottom();
        ui.rect(0, py, W, PANEL_H, 0xe0080c1a);
        ui.rect(0, py, W, 2, 0xff3a4462);
        String[] modes = {"Build", "Edit", "Delete"};
        int[] mcol = {Ui.GOOD, Ui.ACCENT, Ui.BAD};
        for (int i = 0; i < 3; i++) {
            if (ui.button("mode" + i, 10, py + 8 + i * 68, 150, 62, modes[i], null, mode == i ? mcol[i] : 0xff4a5472)) {
                mode = i;
                g.sfx(Sfx.CLICK);
            }
        }
        float cx = 175, cw = W - cx - 10;
        if (mode == BUILD) drawBuildPanel(cx, py, cw);
        else if (mode == EDIT) drawEditPanel(cx, py, cw);
        else {
            ui.text("Tap objects to delete them.", cx + 20, py + 30, 30, 0xffffffff, Font.LEFT);
            if (ui.button("del_sel", cx + 20, py + 90, 360, 84, "Delete selected (" + selection.size() + ")", "ic_trash", Ui.BAD, !selection.isEmpty())) {
                checkpoint();
                level.objects.removeAll(selection);
                selection.clear();
                g.sfx(Sfx.DELETE);
            }
            if (ui.button("del_all", cx + 400, py + 90, 330, 84, "Clear level", "ic_x", 0xff884040)) {
                checkpoint();
                level.objects.clear();
                selection.clear();
            }
        }
    }

    private void drawBuildPanel(float x, float py, float w) {
        // categories
        float tw = Math.min(150, w / ObjDef.CAT_NAMES.length);
        for (int c = 0; c < ObjDef.CAT_NAMES.length; c++) {
            boolean sel = c == category;
            if (ui.button("cat" + c, x + c * tw, py + 6, tw - 6, 52, ObjDef.CAT_NAMES[c], null, sel ? Ui.WARN : 0xff3a4462)) {
                category = c;
                paletteScroll = 0;
                ui.setScroll("palette", 0);
            }
        }
        // object buttons
        ArrayList<ObjDef> items = new ArrayList<ObjDef>();
        for (ObjDef d : Objs.ALL) if (d.category == category) items.add(d);
        float cell = 92;
        float gy = py + 66;
        int rows = 1;
        float contentW = items.size() * cell;
        // horizontal scroll via drag
        if (ui.down && ui.dragging && ui.startY > gy && ui.startY < gy + cell * rows && Math.abs(ui.px - ui.startX) > Math.abs(ui.py - ui.startY)) {
            paletteScroll -= (ui.px - prevPx);
        }
        prevPx = ui.px;
        paletteScroll = Math.max(0, Math.min(Math.max(0, contentW - w), paletteScroll));
        for (int i = 0; i < items.size(); i++) {
            ObjDef d = items.get(i);
            float bx = x + i * cell - paletteScroll;
            if (bx < x - cell || bx > x + w) continue;
            boolean sel = d.id == selectedId;
            ui.panel(bx + 4, gy + 4, cell - 8, cell - 8, sel ? 0xff22325c : 0xc0101830, sel ? Ui.WARN : 0xff2a3452, 16);
            drawObjIcon(d, bx + cell / 2, gy + cell / 2, cell * 0.62f);
            if (ui.click("obj" + d.id, bx, gy, cell, cell)) {
                selectedId = d.id;
                g.sfx(Sfx.CLICK);
            }
        }
        ObjDef cur = Objs.get(selectedId);
        if (cur != null) ui.text(cur.name, x + 4, py + 166, 24, Ui.DIM, Font.LEFT);
        ui.text("Tap the grid to place" + (swipe ? " (swipe paints)" : "") + "  |  Group for new triggers: " + groupValue,
                x + w - 4, py + 166, 22, 0xff7a84a0, Font.RIGHT);
    }

    private float prevPx;

    /** Draws an object preview (palette/editor) in UI space. */
    private void drawObjIcon(ObjDef d, float cx, float cy, float size) {
        Batch b = ui.b;
        if (d.kind == ObjDef.TRIGGER) {
            b.setColor(Col.mul(d.editorColor, 0.35f), 1f);
            b.drawCentered(b.atlas.get("circle"), cx, cy, size, size, 0);
            b.setColor(d.editorColor, 1f);
            b.drawCentered(b.atlas.get("ring_thick"), cx, cy, size, size, 0);
            ui.text(d.editorLabel, cx, cy - size * 0.16f, size * 0.24f, 0xffffffff, Font.CENTER);
            return;
        }
        if (d.kind == ObjDef.STARTPOS) {
            ui.icon("ic_play", cx, cy, size * 0.8f, 0xff3ae8ff);
            return;
        }
        if (d.kind == ObjDef.TEXT) {
            ui.text("Aa", cx, cy - size * 0.3f, size * 0.55f, 0xffffffff, Font.CENTER);
            return;
        }
        float sc = size / Math.max(d.w, d.h);
        LevelObject tmp = new LevelObject(d.id, 0, 0);
        int main = level.colors[d.defCh];
        int sec = level.colors[d.defCh2];
        b.push();
        b.translate(cx, cy);
        b.scale(sc, -sc);
        b.setTransform(ui.scale * sc, 0, 0, ui.scale * sc, cx * ui.scale, (Ui.H - cy) * ui.scale, false);
        for (int pass = 0; pass < 2; pass++) {
            b.setBlend(pass == 0 ? RenderBackend.BLEND_ADD : RenderBackend.BLEND_NORMAL);
            wr.drawObj(b, d, tmp, 0, 0, 0, 1f, main, sec, level.colors[Channels.BG], 1f, pass, g.menuTime);
        }
        b.setBlend(RenderBackend.BLEND_NORMAL);
        b.pop();
        ui.begin();
    }

    private void drawEditPanel(float x, float py, float w) {
        float bs = 70, gap = 6;
        float y1 = py + 8, y2 = py + 8 + bs + gap;
        float step = bigNudge ? 1f : 0.1f;
        boolean has = !selection.isEmpty();
        float bx = x;
        if (ui.button("n_l", bx, y1, bs, bs, null, "ic_left", 0xffaab4d0, has)) transformSelection(0, -step, 0);
        if (ui.button("n_d", bx + bs + gap, y2, bs, bs, null, "ic_down", 0xffaab4d0, has)) transformSelection(0, 0, -step);
        if (ui.button("n_u", bx + bs + gap, y1, bs, bs, null, "ic_up", 0xffaab4d0, has)) transformSelection(0, 0, step);
        if (ui.button("n_r", bx + 2 * (bs + gap), y1, bs, bs, null, "ic_right", 0xffaab4d0, has)) transformSelection(0, step, 0);
        if (ui.button("n_big", bx, y2, bs, bs, bigNudge ? "1" : ".1", null, Ui.WARN)) bigNudge = !bigNudge;
        if (ui.button("n_free", bx + 2 * (bs + gap), y2, bs, bs, g.save.getB("ed.freeMove", false) ? "free" : "snap", null, 0xff8a7aff)) {
            g.save.setB("ed.freeMove", !g.save.getB("ed.freeMove", false));
        }
        bx += 3 * (bs + gap) + 14;
        if (ui.button("r_ccw", bx, y1, bs, bs, null, "ic_rotl", 0xffaab4d0, has)) transformSelection(1, -90, 0);
        if (ui.button("r_cw", bx + bs + gap, y1, bs, bs, null, "ic_rotr", 0xffaab4d0, has)) transformSelection(1, 90, 0);
        if (ui.button("r_ccw15", bx, y2, bs, bs, "-15", null, 0xffaab4d0, has)) transformSelection(1, -15, 0);
        if (ui.button("r_cw15", bx + bs + gap, y2, bs, bs, "+15", null, 0xffaab4d0, has)) transformSelection(1, 15, 0);
        bx += 2 * (bs + gap) + 14;
        if (ui.button("f_x", bx, y1, bs, bs, null, "ic_flipx", 0xffaab4d0, has)) transformSelection(2, 0, 0);
        if (ui.button("f_y", bx, y2, bs, bs, null, "ic_flipy", 0xffaab4d0, has)) transformSelection(3, 0, 0);
        bx += bs + gap + 14;
        if (ui.button("s_up", bx, y1, bs, bs, "S+", null, 0xffaab4d0, has)) transformSelection(4, 0.25f, 0);
        if (ui.button("s_dn", bx, y2, bs, bs, "S-", null, 0xffaab4d0, has)) transformSelection(4, -0.25f, 0);
        bx += bs + gap + 14;
        if (ui.button("dup", bx, y1, bs, bs, null, "ic_copy", Ui.GOOD, has)) duplicateSelection();
        if (ui.button("desel", bx, y2, bs, bs, null, "ic_x", 0xffaab4d0, has)) selection.clear();
        bx += bs + gap + 14;
        float pw = Math.max(200, x + w - bx);
        if (ui.button("props", bx, y1, Math.min(260, pw), bs, "Edit object", "ic_edit", Ui.WARN, has)) {
            overlay = OV_PROPS;
            g.sfx(Sfx.CLICK);
        }
        String info = has ? selection.size() + " selected" : "Tap an object to select";
        if (selection.size() == 1) info = selection.get(0).def().name;
        ui.text(info, bx + 4, y2 + 20, 24, Ui.DIM, Font.LEFT);
    }

    // ------------------------------------------------------------------ properties overlay
    private float numField(String id, String label, float value, float step, float min, float max, float x, float y, float w, final boolean integer) {
        float h = 64;
        ui.text(label, x, y + 18, 24, Ui.DIM, Font.LEFT);
        float fx = x + w - 300;
        if (ui.button(id + "-", fx, y, 70, h, "-", null, 0xffaab4d0)) value = Math.max(min, value - step);
        String vs = integer ? Integer.toString((int) value) : trim(value);
        ui.panel(fx + 80, y, 140, h, 0xff101830, 0xff3a4462, 14);
        ui.text(vs, fx + 150, y + 16, 28, 0xffffffff, Font.CENTER);
        if (ui.click(id + "v", fx + 80, y, 140, h)) {
            final String key = id;
            g.platform.requestText(label, vs, 10, new Platform.TextCallback() {
                public void onText(String text) {
                    try {
                        pendingNum = Float.parseFloat(text.trim());
                        pendingKey = key;
                    } catch (NumberFormatException e) {
                        // ignore
                    }
                }
            });
        }
        if (ui.button(id + "+", fx + 230, y, 70, h, "+", null, 0xffaab4d0)) value = Math.min(max, value + step);
        if (pendingKey != null && pendingKey.equals(id)) {
            value = Math.max(min, Math.min(max, integer ? Math.round(pendingNum) : pendingNum));
            pendingKey = null;
        }
        return value;
    }

    private String pendingKey;
    private float pendingNum;

    private static String trim(float v) {
        String s = String.format(java.util.Locale.US, "%.2f", v);
        while (s.contains(".") && (s.endsWith("0") || s.endsWith("."))) s = s.substring(0, s.length() - 1);
        return s;
    }

    private boolean checkField(String id, String label, boolean v, float x, float y, float w) {
        return ui.toggle(id, x, y, w, 56, label, v) ? !v : v;
    }

    private int colorPicker(String id, int color, float x, float y, float w) {
        float[] hsv = Col.toHsv(color);
        ui.b.setColor(color, 1f);
        ui.panel(x, y, 90, 90, color, 0xffffffff, 16);
        float sx = x + 110, sw = w - 110;
        float h = ui.slider(id + "h", sx, y - 10, sw, 64, "Hue", hsv[0] / 360f, null);
        float s = ui.slider(id + "s", sx, y + 56, sw, 64, "Saturation", hsv[1], null);
        float v = ui.slider(id + "v", sx, y + 122, sw, 64, "Brightness", hsv[2], null);
        int nc = color;
        if (h != hsv[0] / 360f || s != hsv[1] || v != hsv[2]) nc = Col.hsv(h * 360f, s, v);
        // swatches
        int[] sw2 = {0xffffffff, 0xff000000, 0xffff3b3b, 0xffffa23a, 0xffffd23a, 0xff4cff6a, 0xff3ae8ff, 0xff3a7bff,
                0xffb07bff, 0xffff5ad7, 0xff1a2a6e, 0xff2a0a3a, 0xff0a2a2a, 0xff3a3a3a};
        float cs = Math.min(52, (w) / sw2.length);
        for (int i = 0; i < sw2.length; i++) {
            float cx = x + i * cs, cy = y + 196;
            ui.b.setColor(sw2[i], 1f);
            ui.b.drawCentered(ui.b.atlas.get("circle"), cx + cs / 2, cy + cs / 2, cs * 0.8f, cs * 0.8f, 0);
            if (ui.click(id + "sw" + i, cx, cy, cs, cs)) nc = sw2[i];
        }
        return nc;
    }

    private void drawProps() {
        float W = ui.W;
        ui.dim(0.65f);
        if (selection.isEmpty()) { overlay = OV_NONE; return; }
        LevelObject o = selection.get(0);
        ObjDef d = o.def();
        float pw = Math.min(1100, W - 60), ph = Ui.H - 40;
        float px = W / 2 - pw / 2, py = 20;
        ui.panel(px, py, pw, ph, 0xf80a1024, Ui.WARN, 26);
        ui.text(selection.size() > 1 ? selection.size() + " objects" : d.name, px + 30, py + 20, 36, 0xffffffff, Font.LEFT);
        if (ui.button("pr_close", px + pw - 200, py + 14, 180, 70, "Done", "ic_check", Ui.GOOD)) { overlay = OV_NONE; return; }
        float x = px + 30, w = pw - 60;
        float off = ui.beginScroll("props", px, py + 100, pw, ph - 110, 1500);
        float y = py + 110 - off;
        String before = LevelIO.write(level);
        // trigger-specific
        if (d.kind == ObjDef.TRIGGER) {
            int sub = d.sub;
            if (sub != Objs.T_COLOR && sub != Objs.T_SHAKE && !(sub == Objs.T_PULSE && !o.pulseGroup)) {
                o.tg = (int) numField("tg", "Target group", o.tg, 1, 0, 999, x, y, w, true); y += 76;
            }
            switch (sub) {
                case Objs.T_MOVE:
                    o.dx = numField("dx", "Move X (blocks)", o.dx, 0.5f, -500, 500, x, y, w, false); y += 76;
                    o.dy = numField("dy", "Move Y (blocks)", o.dy, 0.5f, -500, 500, x, y, w, false); y += 76;
                    break;
                case Objs.T_ROTATE:
                    o.cg = (int) numField("cg", "Center group (0 = in place)", o.cg, 1, 0, 999, x, y, w, true); y += 76;
                    o.deg = numField("deg", "Degrees (clockwise)", o.deg, 15, -3600, 3600, x, y, w, false); y += 76;
                    break;
                case Objs.T_ALPHA:
                    o.opacity = numField("op", "Opacity", o.opacity, 0.1f, 0, 1, x, y, w, false); y += 76;
                    break;
                case Objs.T_TOGGLE:
                    o.on = checkField("on", "Activate group (off = hide)", o.on, x, y, w); y += 70;
                    break;
                case Objs.T_SPAWN:
                    o.delay = numField("dl", "Delay (s)", o.delay, 0.1f, 0, 60, x, y, w, false); y += 76;
                    break;
                case Objs.T_COLOR:
                    o.tch = channelField("tch", o.tch, x, y, w); y += 76;
                    o.color = colorPicker("col", o.color, x, y + 10, w); y += 270;
                    break;
                case Objs.T_PULSE:
                    boolean pg = checkField("pg", "Pulse a group (off = channel)", o.pulseGroup, x, y, w); y += 70;
                    o.pulseGroup = pg;
                    if (!pg) { o.tch = channelField("tch", o.tch, x, y, w); y += 76; }
                    o.color = colorPicker("pcol", o.color, x, y + 10, w); y += 270;
                    o.fadeIn = numField("fi", "Fade in (s)", o.fadeIn, 0.05f, 0, 10, x, y, w, false); y += 76;
                    o.hold = numField("ho", "Hold (s)", o.hold, 0.05f, 0, 10, x, y, w, false); y += 76;
                    o.fadeOut = numField("fo", "Fade out (s)", o.fadeOut, 0.05f, 0, 10, x, y, w, false); y += 76;
                    break;
                case Objs.T_SHAKE:
                    o.strength = numField("str", "Strength", o.strength, 0.1f, 0, 5, x, y, w, false); y += 76;
                    break;
                default: break;
            }
            if (sub == Objs.T_MOVE || sub == Objs.T_ROTATE || sub == Objs.T_ALPHA || sub == Objs.T_COLOR || sub == Objs.T_SHAKE) {
                o.dur = numField("dur", "Duration (s)", o.dur, 0.1f, 0, 60, x, y, w, false); y += 76;
            }
            if (sub == Objs.T_MOVE || sub == Objs.T_ROTATE) {
                ui.text("Easing", x, y + 18, 24, Ui.DIM, Font.LEFT);
                if (ui.button("ease", x + w - 300, y, 300, 64, Ease.NAMES[o.ease], null, Ui.ACCENT)) o.ease = (o.ease + 1) % Ease.NAMES.length;
                y += 76;
            }
            boolean tt = checkField("tt", "Touch triggered", o.touch, x, y, w); y += 70;
            boolean st = checkField("st", "Spawn triggered only", o.spawn, x, y, w); y += 70;
            o.touch = tt;
            o.spawn = st;
        } else if (d.kind == ObjDef.STARTPOS) {
            ui.text("Mode", x, y + 18, 24, Ui.DIM, Font.LEFT);
            if (ui.button("sp_mode", x + w - 300, y, 300, 64, Objs.MODE_NAMES[o.mode], null, Objs.MODE_COLORS[o.mode])) o.mode = (o.mode + 1) % 8;
            y += 76;
            ui.text("Speed", x, y + 18, 24, Ui.DIM, Font.LEFT);
            if (ui.button("sp_speed", x + w - 300, y, 300, 64, Objs.SPEED_NAMES[o.speed], null, Objs.SPEED_COLORS[o.speed])) o.speed = (o.speed + 1) % 5;
            y += 76;
            o.grav = checkField("sp_g", "Flipped gravity", o.grav, x, y, w); y += 70;
            o.mini = checkField("sp_m", "Mini size", o.mini, x, y, w); y += 70;
            o.dual = checkField("sp_d", "Dual", o.dual, x, y, w); y += 70;
            ui.text("Select this start position and press Test to start from it.", x, y + 10, 22, Ui.DIM, Font.LEFT);
            y += 50;
        } else if (d.kind == ObjDef.TEXT) {
            ui.text("Text: " + o.text, x, y + 18, 26, 0xffffffff, Font.LEFT);
            final LevelObject to = o;
            if (ui.button("txt", x + w - 300, y, 300, 64, "Change", "ic_text", Ui.ACCENT)) {
                g.platform.requestText("Text", o.text, 40, new Platform.TextCallback() {
                    public void onText(String text) { checkpoint(); to.text = text; dirty = true; }
                });
            }
            y += 76;
        } else if ((d.kind == ObjDef.PORTAL && d.sub == Objs.P_TELEPORT) || (d.kind == ObjDef.ORB && d.sub == Objs.O_TRIGGER)) {
            o.tg = (int) numField("tg", d.kind == ObjDef.ORB ? "Spawn group" : "Exit group", o.tg, 1, 0, 999, x, y, w, true); y += 76;
        }
        // groups (all objects)
        y += 10;
        ui.text("Groups: " + groupsText(o), x, y + 18, 26, Ui.WARN, Font.LEFT);
        y += 64;
        groupValue = (int) numField("gv", "Group id", groupValue, 1, 1, 999, x, y, w, true);
        y += 76;
        if (ui.button("g_add", x, y, 220, 64, "Add group", "ic_plus", Ui.GOOD)) {
            for (LevelObject s : selection) s.addGroup(groupValue);
        }
        if (ui.button("g_rem", x + 240, y, 260, 64, "Remove group", "ic_minus", Ui.BAD)) {
            for (LevelObject s : selection) s.removeGroup(groupValue);
        }
        if (ui.button("g_next", x + 520, y, 220, 64, "Next free", null, Ui.ACCENT)) groupValue = nextFreeGroup();
        y += 84;
        if (d.colorable && d.kind != ObjDef.TRIGGER) {
            int ch = channelField("ch", o.mainChannel(), x, y, w);
            if (ch != o.mainChannel()) for (LevelObject s : selection) s.ch = ch;
            y += 76;
        }
        int z = (int) numField("z", "Z order", o.z, 1, -20, 20, x, y, w, true);
        if (z != o.z) for (LevelObject s : selection) s.z = z;
        y += 76;
        float sc = numField("sc", "Scale", o.scale, 0.25f, 0.25f, 4f, x, y, w, false);
        if (sc != o.scale) for (LevelObject s : selection) s.scale = sc;
        y += 76;
        float rot = numField("rot", "Rotation", o.rot, 15, -360, 360, x, y, w, false);
        if (rot != o.rot) for (LevelObject s : selection) s.rot = rot;
        ui.endScroll();
        String after = LevelIO.write(level);
        if (!after.equals(before)) {
            undo.add(before);
            if (undo.size() > 60) undo.remove(0);
            redo.clear();
            unsaved = true;
            dirty = true;
        }
    }

    private int channelField(String id, int ch, float x, float y, float w) {
        ui.text("Color channel", x, y + 18, 24, Ui.DIM, Font.LEFT);
        int idx = 0;
        for (int i = 0; i < Channels.ORDER.length; i++) if (Channels.ORDER[i] == ch) idx = i;
        if (ui.button(id + "p", x + w - 300, y, 70, 64, "<", null, 0xffaab4d0)) idx = (idx - 1 + Channels.ORDER.length) % Channels.ORDER.length;
        ui.panel(x + w - 220, y, 140, 64, level.colors[Channels.ORDER[idx]], 0xffffffff, 14);
        ui.textOutlined(Channels.name(Channels.ORDER[idx]), x + w - 150, y + 16, 26, 0xffffffff, Font.CENTER);
        if (ui.button(id + "n", x + w - 70, y, 70, 64, ">", null, 0xffaab4d0)) idx = (idx + 1) % Channels.ORDER.length;
        return Channels.ORDER[idx];
    }

    private static String groupsText(LevelObject o) {
        if (o.groups.length == 0) return "none";
        StringBuilder s = new StringBuilder();
        for (int gid : o.groups) { if (s.length() > 0) s.append(", "); s.append(gid); }
        return s.toString();
    }

    // ------------------------------------------------------------------ settings overlay
    private void drawSettings() {
        float W = ui.W;
        ui.dim(0.65f);
        float pw = Math.min(1160, W - 40), ph = Ui.H - 30;
        float px = W / 2 - pw / 2, py = 15;
        ui.panel(px, py, pw, ph, 0xf80a1024, Ui.ACCENT, 26);
        String[] tabs = {"Level", "Colors", "Song"};
        for (int i = 0; i < 3; i++) {
            if (ui.button("st" + i, px + 20 + i * 200, py + 14, 190, 66, tabs[i], null, settingsTab == i ? Ui.ACCENT : 0xff3a4462)) settingsTab = i;
        }
        if (ui.button("st_close", px + pw - 200, py + 14, 180, 66, "Done", "ic_check", Ui.GOOD)) { overlay = OV_NONE; return; }
        String before = LevelIO.write(level);
        float x = px + 30, w = pw - 60, y = py + 100;
        if (settingsTab == 0) {
            float off = ui.beginScroll("lvset", px, y, pw, ph - 110, 1000);
            y -= off;
            ui.text("Name: " + level.name, x, y + 18, 28, 0xffffffff, Font.LEFT);
            if (ui.button("ls_name", x + w - 240, y, 240, 64, "Rename", "ic_text", Ui.ACCENT)) {
                g.platform.requestText("Level name", level.name, 28, new Platform.TextCallback() {
                    public void onText(String text) {
                        if (text.trim().length() > 0) { checkpoint(); level.name = text.trim(); }
                    }
                });
            }
            y += 80;
            float half = (w - 30) / 2;
            ui.text("Start mode", x, y + 18, 24, Ui.DIM, Font.LEFT);
            if (ui.button("ls_mode", x + half - 260, y, 260, 64, Objs.MODE_NAMES[level.startMode], null, Objs.MODE_COLORS[level.startMode])) level.startMode = (level.startMode + 1) % 8;
            ui.text("Start speed", x + half + 30, y + 18, 24, Ui.DIM, Font.LEFT);
            if (ui.button("ls_speed", x + w - 260, y, 260, 64, Objs.SPEED_NAMES[level.startSpeed], null, Objs.SPEED_COLORS[level.startSpeed])) level.startSpeed = (level.startSpeed + 1) % 5;
            y += 80;
            level.startMini = checkField("ls_mini", "Start mini", level.startMini, x, y, half);
            level.startGrav = checkField("ls_grav", "Start upside down", level.startGrav, x + half + 30, y, half);
            y += 72;
            level.startDual = checkField("ls_dual", "Start in dual", level.startDual, x, y, half);
            level.twoPlayer = checkField("ls_2p", "2-player (split touch in dual)", level.twoPlayer, x + half + 30, y, half);
            y += 72;
            level.platformer = checkField("ls_plat", "Platformer mode", level.platformer, x, y, half);
            y += 80;
            ui.text("Background", x, y + 18, 24, Ui.DIM, Font.LEFT);
            if (ui.button("ls_bg", x + half - 260, y, 260, 64, Background.NAMES[level.bgStyle], null, Ui.ACCENT2)) level.bgStyle = (level.bgStyle + 1) % Background.NAMES.length;
            ui.text("Ground", x + half + 30, y + 18, 24, Ui.DIM, Font.LEFT);
            if (ui.button("ls_gr", x + w - 260, y, 260, 64, Background.GROUND_NAMES[level.groundStyle], null, Ui.ACCENT2)) level.groundStyle = (level.groundStyle + 1) % Background.GROUND_NAMES.length;
            y += 80;
            ui.text("Difficulty", x, y + 18, 24, Ui.DIM, Font.LEFT);
            if (ui.button("ls_diff", x + half - 260, y, 260, 64, Level.DIFF_NAMES[level.difficulty], null, Level.DIFF_COLORS[level.difficulty])) level.difficulty = (level.difficulty + 1) % 7;
            y += 90;
            ui.text("Objects: " + level.objects.size() + "   Length: " + (int) level.endX() + " blocks (" + trim(level.timeAtX(level.endX())) + " s)", x, y, 24, Ui.DIM, Font.LEFT);
            y += 40;
            ui.text("Tip: Platformer levels need an End Gate (Special tab). Checkpoint flags act as respawn points.", x, y, 22, Ui.DIM, Font.LEFT);
            ui.endScroll();
        } else if (settingsTab == 1) {
            // channel list on the left, picker on the right
            float lw = 300;
            float off = ui.beginScroll("chlist", x, y, lw, ph - 120, Channels.ORDER.length * 62);
            for (int i = 0; i < Channels.ORDER.length; i++) {
                int ch = Channels.ORDER[i];
                float yy = y + i * 62 - off;
                boolean sel = ch == colorChannel;
                ui.panel(x, yy, lw - 10, 54, sel ? 0xff22325c : 0xc0101830, sel ? Ui.WARN : 0xff2a3452, 14);
                ui.b.setColor(level.colors[ch], 1f);
                ui.b.drawCentered(ui.b.atlas.get("circle"), x + 32, yy + 27, 34, 34, 0);
                ui.text(Channels.name(ch), x + 64, yy + 12, 26, 0xffffffff, Font.LEFT);
                if (ui.click("chs" + ch, x, yy, lw - 10, 54)) colorChannel = ch;
            }
            ui.endScroll();
            float cx = x + lw + 30;
            ui.text("Channel " + Channels.name(colorChannel) + " base color", cx, y, 30, 0xffffffff, Font.LEFT);
            level.colors[colorChannel] = colorPicker("chpick", level.colors[colorChannel], cx, y + 70, w - lw - 30);
            ui.text("Objects use the Block / Hazard / Deco channels by default.\nColor and Pulse triggers change channels during play.", cx, y + 360, 22, Ui.DIM, Font.LEFT);
        } else {
            float off = ui.beginScroll("songs", x, y, w, ph - 200, Songs.ALL.length * 76);
            for (int i = 1; i < Songs.ALL.length; i++) {
                float yy = y + (i - 1) * 76 - off;
                boolean sel = level.song == i;
                ui.panel(x, yy, w, 66, sel ? 0xff22325c : 0xc0101830, sel ? Ui.WARN : 0xff2a3452, 16);
                ui.text(Songs.ALL[i].name, x + 24, yy + 14, 30, 0xffffffff, Font.LEFT);
                ui.text((int) Songs.ALL[i].bpm + " BPM  |  " + (int) Songs.ALL[i].lengthSeconds() + " s", x + w - 360, yy + 18, 24, Ui.DIM, Font.LEFT);
                if (ui.button("sp" + i, x + w - 90, yy + 4, 80, 58, null, previewing && g.mixer.isPlaying(i) ? "ic_stop" : "ic_play", Ui.GOOD)) {
                    if (previewing && g.mixer.isPlaying(i)) { g.mixer.stopMusic(0.1f); previewing = false; }
                    else { g.mixer.playSong(i, 0, true); previewing = true; }
                }
                if (ui.click("ss" + i, x, yy, w - 100, 66)) level.song = i;
            }
            ui.endScroll();
            level.songOffset = numField("soff", "Song start offset (s)", level.songOffset, 0.1f, 0, 120, x, py + ph - 90, w, false);
        }
        String after = LevelIO.write(level);
        if (!after.equals(before)) {
            undo.add(before);
            if (undo.size() > 60) undo.remove(0);
            redo.clear();
            unsaved = true;
            dirty = true;
        }
    }

    private void drawExit() {
        float W = ui.W;
        ui.dim(0.7f);
        float pw = 820, ph = 280, px = W / 2 - pw / 2, py = Ui.H / 2 - ph / 2;
        ui.panel(px, py, pw, ph, 0xf0101830, Ui.ACCENT, 28);
        ui.text("Leave the editor?", W / 2, py + 40, 40, 0xffffffff, Font.CENTER);
        if (ui.button("x_save", px + 40, py + 160, 240, 84, "Save & exit", null, Ui.GOOD)) {
            save();
            g.mixer.stopMusic(0.1f);
            g.setScreen(new CreateScreen(g));
        }
        if (ui.button("x_nosave", px + 290, py + 160, 240, 84, "Discard", null, Ui.BAD)) {
            g.mixer.stopMusic(0.1f);
            g.setScreen(new CreateScreen(g));
        }
        if (ui.button("x_cancel", px + 540, py + 160, 240, 84, "Cancel", null, 0xffaab4d0)) overlay = OV_NONE;
    }

    private void drawHelp() {
        float W = ui.W;
        ui.dim(0.75f);
        float pw = Math.min(1100, W - 60), ph = Ui.H - 60;
        float px = W / 2 - pw / 2, py = 30;
        ui.panel(px, py, pw, ph, 0xf80a1024, Ui.ACCENT, 26);
        ui.text("Editor help", px + 30, py + 20, 36, 0xffffffff, Font.LEFT);
        String help = "BUILD: pick a category and object, tap the grid to place it.\n" +
                "EDIT: tap an object to select it, drag it to move. Arrows nudge, rotate/flip/scale\n" +
                "   and duplicate below. 'Edit object' opens groups, colors and trigger settings.\n" +
                "DELETE: tap objects to remove them.\n" +
                "Swipe toggle (top bar): paint objects in Build, box-select in Edit.\n" +
                "Drag with one finger to pan, pinch with two fingers to zoom.\n" +
                "Yellow lines mark the music beats (bars are brighter) for syncing.\n" +
                "Triggers fire when the player crosses them (or on touch / from Spawn triggers):\n" +
                "   Move, Rotate, Alpha and Toggle affect groups; Color and Pulse affect channels.\n" +
                "Teleport portals send the player to the object with their exit group.\n" +
                "Test plays the level from the start, or from a selected Start Position.";
        ui.text(help, px + 30, py + 90, 24, Ui.DIM, Font.LEFT);
        if (ui.button("help_close", px + pw - 220, py + ph - 100, 190, 76, "OK", null, Ui.GOOD)) overlay = OV_NONE;
    }
}
