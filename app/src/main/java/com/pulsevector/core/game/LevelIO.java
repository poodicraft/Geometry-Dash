package com.pulsevector.core.game;

import java.util.Locale;

/** Text serialization of levels. */
public final class LevelIO {
    private LevelIO() {}

    private static String f(float v) {
        if (v == (int) v) return Integer.toString((int) v);
        String s = String.format(Locale.US, "%.4f", v);
        while (s.endsWith("0")) s = s.substring(0, s.length() - 1);
        if (s.endsWith(".")) s = s.substring(0, s.length() - 1);
        return s;
    }

    public static String esc(String s) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == ';' || c == '=' || c == '\n' || c == '%' || c == '\r') {
                b.append('%');
                String h = Integer.toHexString(c);
                if (h.length() < 2) h = "0" + h;
                b.append(h);
            } else b.append(c);
        }
        return b.toString();
    }

    public static String unesc(String s) {
        if (s.indexOf('%') < 0) return s;
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '%' && i + 3 <= s.length()) {
                try {
                    b.append((char) Integer.parseInt(s.substring(i + 1, i + 3), 16));
                    i += 2;
                    continue;
                } catch (NumberFormatException e) {
                    // fall through
                }
            }
            b.append(c);
        }
        return b.toString();
    }

    public static String write(Level l) {
        StringBuilder b = new StringBuilder(l.objects.size() * 32 + 512);
        b.append("PVLEVEL 1\n");
        kv(b, "name", esc(l.name));
        kv(b, "author", esc(l.author));
        kv(b, "desc", esc(l.description));
        kv(b, "key", esc(l.key));
        kv(b, "song", "" + l.song);
        kv(b, "songOffset", f(l.songOffset));
        kv(b, "mode", "" + l.startMode);
        kv(b, "speed", "" + l.startSpeed);
        kv(b, "mini", l.startMini ? "1" : "0");
        kv(b, "grav", l.startGrav ? "1" : "0");
        kv(b, "dual", l.startDual ? "1" : "0");
        kv(b, "platformer", l.platformer ? "1" : "0");
        kv(b, "twoPlayer", l.twoPlayer ? "1" : "0");
        kv(b, "bg", "" + l.bgStyle);
        kv(b, "ground", "" + l.groundStyle);
        kv(b, "difficulty", "" + l.difficulty);
        kv(b, "stars", "" + l.stars);
        StringBuilder cs = new StringBuilder();
        for (int i = 0; i < l.colors.length; i++) {
            if (i > 0) cs.append(',');
            cs.append(Col_toHex(l.colors[i]));
        }
        kv(b, "colors", cs.toString());
        b.append("#objects\n");
        for (LevelObject o : l.objects) {
            writeObj(b, o);
            b.append('\n');
        }
        return b.toString();
    }

    private static String Col_toHex(int c) {
        String s = Integer.toHexString(c & 0xffffff);
        while (s.length() < 6) s = "0" + s;
        return s;
    }

    private static void kv(StringBuilder b, String k, String v) {
        b.append(k).append('=').append(v).append('\n');
    }

    public static void writeObj(StringBuilder b, LevelObject o) {
        LevelObject d = DEFAULT;
        b.append("id=").append(o.id).append(";x=").append(f(o.x)).append(";y=").append(f(o.y));
        if (o.rot != 0) b.append(";r=").append(f(o.rot));
        if (o.flipX) b.append(";fx=1");
        if (o.flipY) b.append(";fy=1");
        if (o.scale != 1) b.append(";s=").append(f(o.scale));
        if (o.ch != 0) b.append(";c=").append(o.ch);
        if (o.ch2 != 0) b.append(";c2=").append(o.ch2);
        if (o.z != 0) b.append(";z=").append(o.z);
        if (o.groups.length > 0) {
            b.append(";g=");
            for (int i = 0; i < o.groups.length; i++) {
                if (i > 0) b.append('.');
                b.append(o.groups[i]);
            }
        }
        ObjDef def = o.def();
        boolean special = def != null && (def.kind == ObjDef.TRIGGER || def.kind == ObjDef.STARTPOS || def.kind == ObjDef.TEXT
                || (def.kind == ObjDef.ORB && def.sub == Objs.O_TRIGGER) || (def.kind == ObjDef.PORTAL && def.sub == Objs.P_TELEPORT));
        if (!special) return;
        if (o.tg != d.tg) b.append(";tg=").append(o.tg);
        if (o.cg != d.cg) b.append(";cg=").append(o.cg);
        if (o.dx != d.dx) b.append(";dx=").append(f(o.dx));
        if (o.dy != d.dy) b.append(";dy=").append(f(o.dy));
        if (o.dur != d.dur) b.append(";dur=").append(f(o.dur));
        if (o.ease != d.ease) b.append(";e=").append(o.ease);
        if (o.opacity != d.opacity) b.append(";op=").append(f(o.opacity));
        if (o.on != d.on) b.append(";on=").append(o.on ? 1 : 0);
        if (o.delay != d.delay) b.append(";dl=").append(f(o.delay));
        if (o.deg != d.deg) b.append(";deg=").append(f(o.deg));
        if (o.color != d.color) b.append(";col=").append(Col_toHex(o.color));
        if (o.fadeIn != d.fadeIn) b.append(";fi=").append(f(o.fadeIn));
        if (o.hold != d.hold) b.append(";ho=").append(f(o.hold));
        if (o.fadeOut != d.fadeOut) b.append(";fo=").append(f(o.fadeOut));
        if (o.pulseGroup) b.append(";pg=1");
        if (o.tch != d.tch) b.append(";tch=").append(o.tch);
        if (o.touch) b.append(";tt=1");
        if (o.spawn) b.append(";st=1");
        if (o.strength != d.strength) b.append(";str=").append(f(o.strength));
        if (o.mode != d.mode) b.append(";m=").append(o.mode);
        if (o.speed != d.speed) b.append(";sp=").append(o.speed);
        if (o.grav) b.append(";gr=1");
        if (o.mini) b.append(";mi=1");
        if (o.dual) b.append(";du=1");
        if (o.text.length() > 0) b.append(";t=").append(esc(o.text));
    }

    private static final LevelObject DEFAULT = new LevelObject();

    public static Level read(String text) {
        Level l = new Level();
        String[] lines = text.split("\n");
        boolean objs = false;
        for (String raw : lines) {
            String line = raw.trim();
            if (line.length() == 0 || line.startsWith("PVLEVEL")) continue;
            if (line.equals("#objects")) { objs = true; continue; }
            if (!objs) {
                int eq = line.indexOf('=');
                if (eq < 0) continue;
                String k = line.substring(0, eq), v = line.substring(eq + 1);
                try {
                    readHeader(l, k, v);
                } catch (RuntimeException e) {
                    // ignore malformed header values
                }
            } else {
                LevelObject o = readObj(line);
                if (o != null && Objs.exists(o.id)) l.objects.add(o);
            }
        }
        return l;
    }

    private static boolean b(String v) { return v.equals("1") || v.equals("true"); }

    private static void readHeader(Level l, String k, String v) {
        if (k.equals("name")) l.name = unesc(v);
        else if (k.equals("author")) l.author = unesc(v);
        else if (k.equals("desc")) l.description = unesc(v);
        else if (k.equals("key")) l.key = unesc(v);
        else if (k.equals("song")) l.song = Integer.parseInt(v);
        else if (k.equals("songOffset")) l.songOffset = Float.parseFloat(v);
        else if (k.equals("mode")) l.startMode = Integer.parseInt(v);
        else if (k.equals("speed")) l.startSpeed = Integer.parseInt(v);
        else if (k.equals("mini")) l.startMini = b(v);
        else if (k.equals("grav")) l.startGrav = b(v);
        else if (k.equals("dual")) l.startDual = b(v);
        else if (k.equals("platformer")) l.platformer = b(v);
        else if (k.equals("twoPlayer")) l.twoPlayer = b(v);
        else if (k.equals("bg")) l.bgStyle = Integer.parseInt(v);
        else if (k.equals("ground")) l.groundStyle = Integer.parseInt(v);
        else if (k.equals("difficulty")) l.difficulty = Integer.parseInt(v);
        else if (k.equals("stars")) l.stars = Integer.parseInt(v);
        else if (k.equals("colors")) {
            String[] p = v.split(",");
            for (int i = 0; i < p.length && i < l.colors.length; i++) {
                try {
                    l.colors[i] = 0xff000000 | (int) Long.parseLong(p[i], 16);
                } catch (NumberFormatException e) {
                    // keep default
                }
            }
        }
    }

    public static LevelObject readObj(String line) {
        LevelObject o = new LevelObject();
        String[] parts = line.split(";");
        try {
            for (String p : parts) {
                int eq = p.indexOf('=');
                if (eq < 0) continue;
                String k = p.substring(0, eq), v = p.substring(eq + 1);
                if (k.equals("id")) o.id = Integer.parseInt(v);
                else if (k.equals("x")) o.x = Float.parseFloat(v);
                else if (k.equals("y")) o.y = Float.parseFloat(v);
                else if (k.equals("r")) o.rot = Float.parseFloat(v);
                else if (k.equals("fx")) o.flipX = b(v);
                else if (k.equals("fy")) o.flipY = b(v);
                else if (k.equals("s")) o.scale = Float.parseFloat(v);
                else if (k.equals("c")) o.ch = Integer.parseInt(v);
                else if (k.equals("c2")) o.ch2 = Integer.parseInt(v);
                else if (k.equals("z")) o.z = Integer.parseInt(v);
                else if (k.equals("g")) {
                    String[] gs = v.split("\\.");
                    int[] g = new int[gs.length];
                    for (int i = 0; i < gs.length; i++) g[i] = Integer.parseInt(gs[i]);
                    o.groups = g;
                } else if (k.equals("tg")) o.tg = Integer.parseInt(v);
                else if (k.equals("cg")) o.cg = Integer.parseInt(v);
                else if (k.equals("dx")) o.dx = Float.parseFloat(v);
                else if (k.equals("dy")) o.dy = Float.parseFloat(v);
                else if (k.equals("dur")) o.dur = Float.parseFloat(v);
                else if (k.equals("e")) o.ease = Integer.parseInt(v);
                else if (k.equals("op")) o.opacity = Float.parseFloat(v);
                else if (k.equals("on")) o.on = b(v);
                else if (k.equals("dl")) o.delay = Float.parseFloat(v);
                else if (k.equals("deg")) o.deg = Float.parseFloat(v);
                else if (k.equals("col")) o.color = 0xff000000 | (int) Long.parseLong(v, 16);
                else if (k.equals("fi")) o.fadeIn = Float.parseFloat(v);
                else if (k.equals("ho")) o.hold = Float.parseFloat(v);
                else if (k.equals("fo")) o.fadeOut = Float.parseFloat(v);
                else if (k.equals("pg")) o.pulseGroup = b(v);
                else if (k.equals("tch")) o.tch = Integer.parseInt(v);
                else if (k.equals("tt")) o.touch = b(v);
                else if (k.equals("st")) o.spawn = b(v);
                else if (k.equals("str")) o.strength = Float.parseFloat(v);
                else if (k.equals("m")) o.mode = Integer.parseInt(v);
                else if (k.equals("sp")) o.speed = Integer.parseInt(v);
                else if (k.equals("gr")) o.grav = b(v);
                else if (k.equals("mi")) o.mini = b(v);
                else if (k.equals("du")) o.dual = b(v);
                else if (k.equals("t")) o.text = unesc(v);
            }
        } catch (RuntimeException e) {
            return null;
        }
        return o;
    }
}
