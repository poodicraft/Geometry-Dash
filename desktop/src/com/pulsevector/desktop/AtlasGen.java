package com.pulsevector.desktop;

import javax.imageio.ImageIO;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.geom.AffineTransform;
import java.awt.geom.Area;
import java.awt.geom.Ellipse2D;
import java.awt.geom.GeneralPath;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.FileWriter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Generates every sprite of the game procedurally (original neon art) and packs them into
 * atlas pages. Run at build time; output goes to app/src/main/assets.
 */
public final class AtlasGen {
    static final int B = 96; // pixels per block
    static final LinkedHashMap<String, BufferedImage> main = new LinkedHashMap<String, BufferedImage>();
    static final LinkedHashMap<String, BufferedImage> icons = new LinkedHashMap<String, BufferedImage>();
    static final Color DARK = new Color(10, 12, 24);

    public static void main(String[] args) throws Exception {
        String out = args.length > 0 ? args[0] : "app/src/main/assets";
        String resDir = args.length > 1 ? args[1] : "app/src/main/res";
        new File(out).mkdirs();
        basics();
        blocks();
        hazards();
        orbsPads();
        portals();
        special();
        deco();
        ui();
        playerIcons();
        StringBuilder idx = new StringBuilder();
        idx.append("page 0 atlas0.png 2048 2048\n");
        idx.append("page 1 atlas1.png 2048 2048\n");
        idx.append("page 2 font.png 1024 1024\n");
        pack(main, 0, 2048, 2048, out + "/atlas0.png", idx);
        pack(icons, 1, 2048, 2048, out + "/atlas1.png", idx);
        String fontIdx = font(out + "/font.png", 2);
        write(out + "/atlas.txt", idx.toString());
        write(out + "/font.txt", fontIdx);
        launcherIcons(resDir);
        System.out.println("atlas: " + main.size() + " main, " + icons.size() + " icon regions");
    }

    static void write(String path, String s) throws Exception {
        FileWriter w = new FileWriter(path);
        w.write(s);
        w.close();
    }

    // ------------------------------------------------------------------ helpers
    static BufferedImage img(int w, int h) { return new BufferedImage(Math.max(1, w), Math.max(1, h), BufferedImage.TYPE_INT_ARGB); }

    static Graphics2D g(BufferedImage im) {
        Graphics2D g = im.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        g.setColor(Color.WHITE);
        return g;
    }

    /** Separable box blur (3 passes ~ gaussian) on all channels. */
    static BufferedImage blur(BufferedImage src, int r) {
        int w = src.getWidth(), h = src.getHeight();
        int[] a = src.getRGB(0, 0, w, h, null, 0, w);
        float[][] ch = new float[4][w * h];
        for (int i = 0; i < a.length; i++) {
            int p = a[i];
            float al = (p >>> 24) / 255f;
            ch[0][i] = al;
            ch[1][i] = ((p >> 16) & 255) / 255f * al;
            ch[2][i] = ((p >> 8) & 255) / 255f * al;
            ch[3][i] = (p & 255) / 255f * al;
        }
        for (int c = 0; c < 4; c++) for (int pass = 0; pass < 3; pass++) { boxH(ch[c], w, h, r); boxV(ch[c], w, h, r); }
        BufferedImage o = img(w, h);
        int[] res = new int[w * h];
        for (int i = 0; i < res.length; i++) {
            float al = Math.min(1, ch[0][i]);
            if (al <= 0.001f) { res[i] = 0; continue; }
            int rr = Math.min(255, (int) (ch[1][i] / al * 255)), gg = Math.min(255, (int) (ch[2][i] / al * 255)), bb = Math.min(255, (int) (ch[3][i] / al * 255));
            res[i] = ((int) (al * 255) << 24) | (rr << 16) | (gg << 8) | bb;
        }
        o.setRGB(0, 0, w, h, res, 0, w);
        return o;
    }

    static void boxH(float[] d, int w, int h, int r) {
        float[] row = new float[w];
        for (int y = 0; y < h; y++) {
            float acc = 0;
            int o = y * w;
            for (int x = -r; x <= r; x++) acc += d[o + Math.max(0, Math.min(w - 1, x))];
            for (int x = 0; x < w; x++) {
                row[x] = acc / (2 * r + 1);
                acc += d[o + Math.min(w - 1, x + r + 1)] - d[o + Math.max(0, x - r)];
            }
            System.arraycopy(row, 0, d, o, w);
        }
    }

    static void boxV(float[] d, int w, int h, int r) {
        float[] col = new float[h];
        for (int x = 0; x < w; x++) {
            float acc = 0;
            for (int y = -r; y <= r; y++) acc += d[Math.max(0, Math.min(h - 1, y)) * w + x];
            for (int y = 0; y < h; y++) {
                col[y] = acc / (2 * r + 1);
                acc += d[Math.min(h - 1, y + r + 1) * w + x] - d[Math.max(0, y - r) * w + x];
            }
            for (int y = 0; y < h; y++) d[y * w + x] = col[y];
        }
    }

    /** Multiplies alpha (brightens a blurred glow). */
    static BufferedImage gain(BufferedImage im, float k) {
        int w = im.getWidth(), h = im.getHeight();
        int[] a = im.getRGB(0, 0, w, h, null, 0, w);
        for (int i = 0; i < a.length; i++) {
            int al = Math.min(255, (int) ((a[i] >>> 24) * k));
            a[i] = (al << 24) | (a[i] & 0xffffff);
        }
        im.setRGB(0, 0, w, h, a, 0, w);
        return im;
    }

    /**
     * Standard object sprite triple: fill (_f), outline (_o) and glow (_g, 1.5x canvas).
     * Shapes are in unit block coordinates (0..wb, 0..hb, y down).
     */
    interface Painter { void paint(Graphics2D g, double s); }

    static void triple(String name, double wb, double hb, Shape fillUnit, Painter outline) {
        int w = (int) Math.round(wb * B), h = (int) Math.round(hb * B);
        AffineTransform sc = AffineTransform.getScaleInstance(B, B);
        BufferedImage f = img(w, h);
        Graphics2D gf = g(f);
        if (fillUnit != null) gf.fill(sc.createTransformedShape(fillUnit));
        gf.dispose();
        BufferedImage o = img(w, h);
        Graphics2D go = g(o);
        outline.paint(go, B);
        go.dispose();
        main.put(name + "_f", f);
        main.put(name + "_o", o);
        main.put(name + "_g", glowOf(o, 1.5));
    }

    static BufferedImage glowOf(BufferedImage o, double factor) {
        int w = o.getWidth(), h = o.getHeight();
        int gw = (int) (w * factor), gh = (int) (h * factor);
        BufferedImage big = img(gw, gh);
        Graphics2D gg = g(big);
        gg.drawImage(o, (gw - w) / 2, (gh - h) / 2, null);
        gg.dispose();
        return gain(blur(big, Math.max(3, B / 14)), 2.2f);
    }

    static BasicStroke stroke(double px) { return new BasicStroke((float) px, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND); }

    static void put(LinkedHashMap<String, BufferedImage> m, String name, BufferedImage im) { m.put(name, im); }

    // ------------------------------------------------------------------ basics
    static void basics() {
        BufferedImage white = img(8, 8);
        Graphics2D g = g(white);
        g.fillRect(0, 0, 8, 8);
        g.dispose();
        main.put("white", white);
        // radial glow
        int s = 128;
        BufferedImage glow = img(s, s);
        for (int y = 0; y < s; y++) for (int x = 0; x < s; x++) {
            double dx = (x + .5) / s * 2 - 1, dy = (y + .5) / s * 2 - 1;
            double d = Math.sqrt(dx * dx + dy * dy);
            double a = Math.max(0, 1 - d);
            a = a * a * (0.6 + 0.4 * a);
            glow.setRGB(x, y, ((int) (a * 255) << 24) | 0xffffff);
        }
        main.put("glow", glow);
        main.put("circle", circle(128, 0));
        main.put("ring", ringImg(128, 0.06));
        main.put("ring_thick", ringImg(128, 0.1));
        // particles
        BufferedImage sq = img(32, 32);
        g = g(sq);
        g.fillRect(4, 4, 24, 24);
        g.dispose();
        main.put("p_square", sq);
        BufferedImage dot = img(32, 32);
        for (int y = 0; y < 32; y++) for (int x = 0; x < 32; x++) {
            double d = Math.hypot(x + .5 - 16, y + .5 - 16) / 16;
            double a = Math.max(0, 1 - d);
            dot.setRGB(x, y, ((int) (Math.min(1, a * 1.6) * 255) << 24) | 0xffffff);
        }
        main.put("p_dot", dot);
        BufferedImage spark = img(64, 16);
        for (int y = 0; y < 16; y++) for (int x = 0; x < 64; x++) {
            double dx = (x + .5 - 32) / 32, dy = (y + .5 - 8) / 8;
            double a = Math.max(0, 1 - Math.sqrt(dx * dx + dy * dy));
            spark.setRGB(x, y, ((int) (Math.min(1, a * 1.8) * 255) << 24) | 0xffffff);
        }
        main.put("p_spark", spark);
        BufferedImage tri = img(32, 32);
        g = g(tri);
        g.fill(poly(16, 3, 29, 28, 3, 28));
        g.dispose();
        main.put("p_tri", tri);
        BufferedImage dia = img(32, 32);
        g = g(dia);
        g.fill(poly(16, 1, 30, 16, 16, 31, 2, 16));
        g.dispose();
        main.put("p_diamond", dia);
        // panel nine-patches (96x96, radius 30)
        main.put("panel", rr(96, 30, 0));
        main.put("panel_o", rr(96, 30, 4));
        BufferedImage pg = img(128, 128);
        g = g(pg);
        g.setStroke(new BasicStroke(10));
        g.draw(new RoundRectangle2D.Double(24, 24, 80, 80, 60, 60));
        g.dispose();
        main.put("panel_g", gain(blur(pg, 8), 1.6f));
        // background shapes
        BufferedImage bs = img(96, 96);
        g = g(bs);
        g.setStroke(new BasicStroke(5));
        g.drawRect(8, 8, 80, 80);
        g.setStroke(new BasicStroke(2));
        g.drawRect(22, 22, 52, 52);
        g.dispose();
        main.put("bg_square", bs);
        BufferedImage bt = img(96, 96);
        g = g(bt);
        g.setStroke(new BasicStroke(5));
        g.draw(poly(48, 8, 88, 84, 8, 84));
        g.dispose();
        main.put("bg_tri", bt);
        BufferedImage lg = img(16, 64);
        for (int y = 0; y < 64; y++) {
            double d = Math.abs(y + .5 - 32) / 32;
            double a = Math.pow(Math.max(0, 1 - d), 2.2);
            for (int x = 0; x < 16; x++) lg.setRGB(x, y, ((int) (a * 255) << 24) | 0xffffff);
        }
        main.put("line_glow", lg);
        // ground tiles (4x4 blocks at 32px/block)
        for (int k = 0; k < 3; k++) {
            BufferedImage t = img(128, 128);
            g = g(t);
            g.setStroke(new BasicStroke(3));
            if (k == 0) {
                g.drawRect(2, 2, 124, 124);
                g.setStroke(new BasicStroke(2));
                g.drawLine(2, 64, 126, 64);
                g.drawLine(64, 2, 64, 126);
            } else if (k == 1) {
                for (int i = 0; i < 4; i++) g.drawLine(0, 16 + i * 32, 128, 16 + i * 32);
                g.drawLine(2, 0, 2, 128);
            } else {
                for (int i = 0; i < 3; i++) {
                    double cx = 32 + (i % 2) * 64, cy = 30 + i * 36;
                    g.draw(hexagon(cx, cy, 26));
                }
            }
            g.dispose();
            main.put("ground_" + k, t);
        }
        BufferedImage leg = img(16, 16);
        g = g(leg);
        g.fillRect(0, 0, 16, 16);
        g.dispose();
        main.put("leg", leg);
    }

    static BufferedImage circle(int s, double inset) {
        BufferedImage im = img(s, s);
        Graphics2D g = g(im);
        g.fill(new Ellipse2D.Double(inset + 1, inset + 1, s - 2 - 2 * inset, s - 2 - 2 * inset));
        g.dispose();
        return im;
    }

    static BufferedImage ringImg(int s, double thick) {
        BufferedImage im = img(s, s);
        Graphics2D g = g(im);
        double t = s * thick;
        g.setStroke(new BasicStroke((float) t));
        g.draw(new Ellipse2D.Double(t / 2 + 1, t / 2 + 1, s - t - 2, s - t - 2));
        g.dispose();
        return im;
    }

    static BufferedImage rr(int s, int r, int stroke) {
        BufferedImage im = img(s, s);
        Graphics2D g = g(im);
        if (stroke == 0) g.fill(new RoundRectangle2D.Double(1, 1, s - 2, s - 2, r * 2, r * 2));
        else {
            g.setStroke(new BasicStroke(stroke));
            g.draw(new RoundRectangle2D.Double(stroke / 2.0 + 1, stroke / 2.0 + 1, s - stroke - 2, s - stroke - 2, r * 2 - stroke, r * 2 - stroke));
        }
        g.dispose();
        return im;
    }

    static Path2D poly(double... p) {
        Path2D.Double path = new Path2D.Double();
        path.moveTo(p[0], p[1]);
        for (int i = 2; i < p.length; i += 2) path.lineTo(p[i], p[i + 1]);
        path.closePath();
        return path;
    }

    static Path2D hexagon(double cx, double cy, double r) {
        double[] p = new double[12];
        for (int i = 0; i < 6; i++) {
            double a = Math.PI / 3 * i + Math.PI / 6;
            p[i * 2] = cx + Math.cos(a) * r;
            p[i * 2 + 1] = cy + Math.sin(a) * r;
        }
        return poly(p);
    }

    static Path2D star(double cx, double cy, double r1, double r2, int n, double rot) {
        double[] p = new double[n * 4];
        for (int i = 0; i < n * 2; i++) {
            double a = Math.PI / n * i - Math.PI / 2 + rot;
            double r = i % 2 == 0 ? r1 : r2;
            p[i * 2] = cx + Math.cos(a) * r;
            p[i * 2 + 1] = cy + Math.sin(a) * r;
        }
        return poly(p);
    }

    // ------------------------------------------------------------------ blocks
    static void blocks() {
        final double t = B * 0.07;
        final double in = t / 2 + 1;
        String[] names = {"basic", "grid", "brick", "core", "dots", "pillar", "glow", "check"};
        for (int k = 0; k < names.length; k++) {
            final int kind = k;
            triple("blk_" + names[k], 1, 1, new Rectangle2D.Double(0, 0, 1, 1), new Painter() {
                public void paint(Graphics2D g, double s) {
                    g.setStroke(new BasicStroke((float) t));
                    g.draw(new Rectangle2D.Double(in, in, s - 2 * in, s - 2 * in));
                    g.setStroke(new BasicStroke((float) (t * 0.45)));
                    switch (kind) {
                        case 1:
                            g.drawLine((int) (s / 3), (int) in, (int) (s / 3), (int) (s - in));
                            g.drawLine((int) (2 * s / 3), (int) in, (int) (2 * s / 3), (int) (s - in));
                            g.drawLine((int) in, (int) (s / 3), (int) (s - in), (int) (s / 3));
                            g.drawLine((int) in, (int) (2 * s / 3), (int) (s - in), (int) (2 * s / 3));
                            break;
                        case 2:
                            g.drawLine((int) in, (int) (s / 2), (int) (s - in), (int) (s / 2));
                            g.drawLine((int) (s / 2), (int) in, (int) (s / 2), (int) (s / 2));
                            g.drawLine((int) (s / 4), (int) (s / 2), (int) (s / 4), (int) (s - in));
                            g.drawLine((int) (3 * s / 4), (int) (s / 2), (int) (3 * s / 4), (int) (s - in));
                            break;
                        case 3:
                            g.draw(new Rectangle2D.Double(s * 0.3, s * 0.3, s * 0.4, s * 0.4));
                            g.fill(new Rectangle2D.Double(s * 0.42, s * 0.42, s * 0.16, s * 0.16));
                            break;
                        case 4:
                            for (int i = 0; i < 3; i++) for (int j = 0; j < 3; j++)
                                g.fill(new Ellipse2D.Double(s * (0.22 + i * 0.28) - s * 0.05, s * (0.22 + j * 0.28) - s * 0.05, s * 0.1, s * 0.1));
                            break;
                        case 5:
                            for (int i = 1; i < 4; i++) g.drawLine((int) (s * i / 4), (int) in, (int) (s * i / 4), (int) (s - in));
                            break;
                        case 6:
                            g.setStroke(new BasicStroke((float) (t * 1.4)));
                            g.draw(new Rectangle2D.Double(s * 0.18, s * 0.18, s * 0.64, s * 0.64));
                            break;
                        case 7:
                            for (int i = 0; i < 2; i++) for (int j = 0; j < 2; j++)
                                if ((i + j) % 2 == 0) g.fill(new Rectangle2D.Double(in + i * (s / 2 - in), in + j * (s / 2 - in), s / 2 - in, s / 2 - in));
                            break;
                        default:
                            g.draw(new Rectangle2D.Double(s * 0.16, s * 0.16, s * 0.68, s * 0.68));
                            break;
                    }
                }
            });
        }
        // slab (bottom half), platform (top 0.3), wall (0.3 wide)
        triple("blk_slab", 1, 1, new Rectangle2D.Double(0, 0.5, 1, 0.5), new Painter() {
            public void paint(Graphics2D g, double s) {
                g.setStroke(new BasicStroke((float) t));
                g.draw(new Rectangle2D.Double(in, s / 2 + in, s - 2 * in, s / 2 - 2 * in));
            }
        });
        triple("blk_plat", 1, 1, new Rectangle2D.Double(0, 0, 1, 0.3), new Painter() {
            public void paint(Graphics2D g, double s) {
                g.setStroke(new BasicStroke((float) t));
                g.draw(new Rectangle2D.Double(in, in, s - 2 * in, s * 0.3 - 2 * in));
                g.setStroke(new BasicStroke((float) (t * 0.5)));
                for (int i = 1; i < 4; i++) g.drawLine((int) (s * i / 4), (int) (s * 0.3), (int) (s * i / 4 - s * 0.08), (int) (s * 0.45));
            }
        });
        triple("blk_wall", 1, 1, new Rectangle2D.Double(0.35, 0, 0.3, 1), new Painter() {
            public void paint(Graphics2D g, double s) {
                g.setStroke(new BasicStroke((float) t));
                g.draw(new Rectangle2D.Double(s * 0.35 + in, in, s * 0.3 - 2 * in, s - 2 * in));
            }
        });
        // slopes: solid below the diagonal from bottom-left to top-right
        triple("slope45", 1, 1, poly(0, 1, 1, 0, 1, 1), new Painter() {
            public void paint(Graphics2D g, double s) {
                g.setStroke(new BasicStroke((float) t, BasicStroke.CAP_ROUND, BasicStroke.JOIN_MITER));
                g.draw(poly(in * 1.5, s - in, s - in, in * 1.5, s - in, s - in));
            }
        });
        triple("slope22", 2, 1, poly(0, 1, 2, 0, 2, 1), new Painter() {
            public void paint(Graphics2D g, double s) {
                g.setStroke(new BasicStroke((float) t, BasicStroke.CAP_ROUND, BasicStroke.JOIN_MITER));
                g.draw(poly(in * 2, s - in, 2 * s - in, in * 1.5, 2 * s - in, s - in));
            }
        });
    }

    // ------------------------------------------------------------------ hazards
    static void hazards() {
        final double t = B * 0.065;
        triple("spike", 1, 1, poly(0.5, 0.02, 0.97, 1, 0.03, 1), new Painter() {
            public void paint(Graphics2D g, double s) {
                g.setStroke(new BasicStroke((float) t, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g.draw(poly(s * 0.5, s * 0.06, s * 0.94, s - t / 2, s * 0.06, s - t / 2));
                g.setStroke(new BasicStroke((float) (t * 0.5)));
                g.draw(poly(s * 0.5, s * 0.42, s * 0.7, s * 0.85, s * 0.3, s * 0.85));
            }
        });
        triple("sspike", 1, 1, poly(0.5, 0.5, 0.95, 1, 0.05, 1), new Painter() {
            public void paint(Graphics2D g, double s) {
                g.setStroke(new BasicStroke((float) t, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g.draw(poly(s * 0.5, s * 0.53, s * 0.92, s - t / 2, s * 0.08, s - t / 2));
            }
        });
        triple("thorns", 1, 1, poly(0, 1, 0.1, 0.68, 0.2, 1, 0.3, 0.64, 0.4, 1, 0.5, 0.66, 0.6, 1, 0.7, 0.64, 0.8, 1, 0.9, 0.68, 1, 1), new Painter() {
            public void paint(Graphics2D g, double s) {
                g.setStroke(new BasicStroke((float) (t * 0.7), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g.draw(poly(0, s, s * 0.1, s * 0.68, s * 0.2, s, s * 0.3, s * 0.64, s * 0.4, s, s * 0.5, s * 0.66, s * 0.6, s, s * 0.7, s * 0.64, s * 0.8, s, s * 0.9, s * 0.68, s, s));
            }
        });
        triple("spikeblk", 1, 1, poly(0.25, 0.05, 0.75, 0.05, 0.75, 0.95, 0.25, 0.95), new Painter() {
            public void paint(Graphics2D g, double s) {
                g.setStroke(new BasicStroke((float) t, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g.draw(poly(s * 0.25, s * 0.05, s * 0.75, s * 0.05, s * 0.75, s * 0.95, s * 0.25, s * 0.95));
                for (int i = 0; i < 3; i++) {
                    double y = s * (0.2 + i * 0.3);
                    g.draw(poly(s * 0.25, y - s * 0.1, s * 0.02, y, s * 0.25, y + s * 0.1));
                    g.draw(poly(s * 0.75, y - s * 0.1, s * 0.98, y, s * 0.75, y + s * 0.1));
                }
            }
        });
        // saw (drawn at 64 px/block to save space: 2.8 blocks -> 180px)
        int ss = 180;
        double c = ss / 2.0;
        Path2D teeth = star(c, c, c - 3, c * 0.72, 14, 0);
        BufferedImage f = img(ss, ss);
        Graphics2D g = g(f);
        g.fill(teeth);
        g.dispose();
        BufferedImage o = img(ss, ss);
        g = g(o);
        g.setStroke(new BasicStroke(6, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(star(c, c, c - 5, c * 0.72, 14, 0));
        g.setStroke(new BasicStroke(4));
        g.draw(new Ellipse2D.Double(c - c * 0.45, c - c * 0.45, c * 0.9, c * 0.9));
        g.fill(new Ellipse2D.Double(c - c * 0.14, c - c * 0.14, c * 0.28, c * 0.28));
        for (int i = 0; i < 3; i++) {
            double a = i * Math.PI * 2 / 3;
            g.drawLine((int) (c + Math.cos(a) * c * 0.14), (int) (c + Math.sin(a) * c * 0.14), (int) (c + Math.cos(a) * c * 0.45), (int) (c + Math.sin(a) * c * 0.45));
        }
        g.dispose();
        main.put("saw_f", f);
        main.put("saw_o", o);
        main.put("saw_g", glowOf(o, 1.5));
    }

    // ------------------------------------------------------------------ orbs & pads
    static void orbsPads() {
        int s = 112;
        main.put("orb_core", circle(s, s * 0.2));
        BufferedImage ring = img(s, s);
        Graphics2D g = g(ring);
        g.setStroke(new BasicStroke(7));
        g.draw(new Ellipse2D.Double(5, 5, s - 10, s - 10));
        g.setStroke(new BasicStroke(3));
        for (int i = 0; i < 4; i++) {
            double a = i * Math.PI / 2;
            g.drawArc(14, 14, s - 28, s - 28, i * 90 + 10, 60);
        }
        g.dispose();
        main.put("orb_ring", ring);
        BufferedImage dash = img(s, s);
        g = g(dash);
        g.setStroke(new BasicStroke(7));
        g.draw(new Ellipse2D.Double(5, 5, s - 10, s - 10));
        g.fill(poly(s * 0.42, s * 0.3, s * 0.72, s * 0.5, s * 0.42, s * 0.7));
        g.fill(poly(s * 0.22, s * 0.36, s * 0.42, s * 0.5, s * 0.22, s * 0.64));
        g.dispose();
        main.put("orb_dash", dash);
        BufferedImage sp = img(s, s);
        g = g(sp);
        g.setStroke(new BasicStroke(7));
        g.draw(new Ellipse2D.Double(5, 5, s - 10, s - 10));
        g.setStroke(new BasicStroke(5, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        for (int i = 0; i < 4; i++) {
            double a = Math.PI / 4 + i * Math.PI / 2;
            g.drawLine((int) (s / 2 + Math.cos(a) * s * 0.15), (int) (s / 2 + Math.sin(a) * s * 0.15), (int) (s / 2 + Math.cos(a) * s * 0.42), (int) (s / 2 + Math.sin(a) * s * 0.42));
        }
        g.dispose();
        main.put("orb_spider", sp);
        BufferedImage tr = img(s, s);
        g = g(tr);
        g.setStroke(new BasicStroke(6, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND, 1, new float[]{12, 9}, 0));
        g.draw(new Ellipse2D.Double(5, 5, s - 10, s - 10));
        g.dispose();
        main.put("orb_trig", tr);
        // pad: flat dome at bottom of block
        BufferedImage pad = img(B, B);
        g = g(pad);
        g.fill(new Ellipse2D.Double(B * 0.08, B * 0.72, B * 0.84, B * 0.4));
        g.setColor(new Color(255, 255, 255, 255));
        g.fill(new Rectangle2D.Double(B * 0.05, B * 0.9, B * 0.9, B * 0.1));
        g.dispose();
        main.put("pad", pad);
        main.put("pad_g", glowOf(pad, 1.5));
    }

    // ------------------------------------------------------------------ portals
    static void portals() {
        int w = (int) (1.2 * B), h = 3 * B;
        BufferedImage o = img(w, h);
        Graphics2D g = g(o);
        g.setStroke(new BasicStroke(B * 0.09f));
        g.draw(new Ellipse2D.Double(w * 0.18, B * 0.08, w * 0.64, h - B * 0.16));
        g.setStroke(new BasicStroke(B * 0.04f));
        g.draw(new Ellipse2D.Double(w * 0.3, B * 0.3, w * 0.4, h - B * 0.6));
        for (int i = 0; i < 3; i++) {
            double y = h * (0.25 + i * 0.25);
            g.fill(poly(w * 0.05, y - B * 0.12, w * 0.2, y, w * 0.05, y + B * 0.12));
            g.fill(poly(w * 0.95, y - B * 0.12, w * 0.8, y, w * 0.95, y + B * 0.12));
        }
        g.dispose();
        main.put("portal_o", o);
        main.put("portal_g", glowOf(o, 1.5));
        BufferedImage in = img(w, h);
        g = g(in);
        g.fill(new Ellipse2D.Double(w * 0.25, B * 0.2, w * 0.5, h - B * 0.4));
        g.dispose();
        main.put("portal_in", gain(blur(in, 10), 0.8f));
        // speed portals: chevrons
        int sw = (int) (1.4 * B), sh = 2 * B;
        int[] chev = {1, 1, 2, 3, 4};
        for (int k = 0; k < 5; k++) {
            BufferedImage sp = img(sw, sh);
            g = g(sp);
            g.setStroke(new BasicStroke(B * 0.12f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            int n = chev[k];
            double step = sw * 0.18;
            double startX = sw / 2.0 - (n - 1) * step / 2 - step * 0.4;
            for (int i = 0; i < n; i++) {
                double x = startX + i * step;
                if (k == 0) g.draw(new Path2D.Double(polyline(x + step * 0.8, sh * 0.25, x, sh * 0.5, x + step * 0.8, sh * 0.75)));
                else g.draw(new Path2D.Double(polyline(x, sh * 0.25, x + step * 0.8, sh * 0.5, x, sh * 0.75)));
            }
            g.setStroke(new BasicStroke(B * 0.05f));
            g.draw(new RoundRectangle2D.Double(6, 6, sw - 12, sh - 12, B * 0.5, B * 0.5));
            g.dispose();
            main.put("speed_" + k, sp);
            if (k == 2) main.put("speed_g", glowOf(sp, 1.5));
        }
        // symbols (64x64 drawn centered on portals at portal size... drawn at full portal size)
        String[] modes = {"cube", "ship", "ball", "ufo", "wave", "robot", "spider", "swing"};
        for (int m = 0; m < 8; m++) main.put("sym_" + modes[m], symbol(w, h, m));
        main.put("sym_down", arrowSym(w, h, 1));
        main.put("sym_up", arrowSym(w, h, -1));
        main.put("sym_updown", arrowSym(w, h, 0));
        main.put("sym_left", sideArrowSym(w, h, -1));
        main.put("sym_right", sideArrowSym(w, h, 1));
        main.put("sym_mini", sizeSym(w, h, 0.18));
        main.put("sym_big", sizeSym(w, h, 0.32));
        main.put("sym_dual", dualSym(w, h, true));
        main.put("sym_single", dualSym(w, h, false));
        main.put("sym_mirror", mirrorSym(w, h));
        main.put("sym_tele", teleSym(w, h));
        main.put("sym_flag", flagSym(w, h));
    }

    static Path2D polyline(double... p) {
        Path2D.Double path = new Path2D.Double();
        path.moveTo(p[0], p[1]);
        for (int i = 2; i < p.length; i += 2) path.lineTo(p[i], p[i + 1]);
        return path;
    }

    static BufferedImage symCanvas(int w, int h) { return img(w, h); }

    static BufferedImage symbol(int w, int h, int mode) {
        BufferedImage im = symCanvas(w, h);
        Graphics2D g = g(im);
        double cx = w / 2.0, cy = h / 2.0, r = w * 0.2;
        g.setStroke(stroke(B * 0.05));
        switch (mode) {
            case 0: g.draw(new Rectangle2D.Double(cx - r, cy - r, 2 * r, 2 * r)); break;
            case 1: g.draw(poly(cx - r * 1.1, cy - r * 0.7, cx + r * 1.2, cy, cx - r * 1.1, cy + r * 0.7, cx - r * 0.5, cy)); break;
            case 2: g.draw(new Ellipse2D.Double(cx - r, cy - r, 2 * r, 2 * r)); g.drawLine((int) (cx - r), (int) cy, (int) (cx + r), (int) cy); break;
            case 3: g.draw(new Ellipse2D.Double(cx - r * 1.2, cy - r * 0.2, r * 2.4, r * 0.8)); g.draw(new Ellipse2D.Double(cx - r * 0.55, cy - r * 0.75, r * 1.1, r * 1.0)); break;
            case 4: g.draw(polyline(cx - r, cy + r, cx, cy - r * 0.2, cx + r, cy + r)); g.draw(polyline(cx - r, cy, cx, cy - r * 1.2, cx + r, cy)); break;
            case 5: g.draw(new Rectangle2D.Double(cx - r * 0.8, cy - r, r * 1.6, r * 1.1)); g.drawLine((int) (cx - r * 0.4), (int) (cy + r * 0.1), (int) (cx - r * 0.6), (int) (cy + r)); g.drawLine((int) (cx + r * 0.4), (int) (cy + r * 0.1), (int) (cx + r * 0.6), (int) (cy + r)); break;
            case 6: g.draw(new Ellipse2D.Double(cx - r * 0.6, cy - r * 0.5, r * 1.2, r * 0.9)); for (int i = -1; i <= 1; i += 2) { g.draw(polyline(cx + i * r * 0.5, cy, cx + i * r * 1.1, cy - r * 0.5, cx + i * r * 1.3, cy + r)); } break;
            default: g.draw(polyline(cx - r * 1.2, cy - r * 0.6, cx, cy + r * 0.3, cx + r * 1.2, cy - r * 0.6)); g.draw(new Ellipse2D.Double(cx - r * 0.35, cy - r * 0.1, r * 0.7, r * 0.7)); break;
        }
        g.dispose();
        return im;
    }

    static BufferedImage arrowSym(int w, int h, int dir) {
        BufferedImage im = symCanvas(w, h);
        Graphics2D g = g(im);
        double cx = w / 2.0, cy = h / 2.0, r = w * 0.2;
        if (dir != 0) {
            g.fill(poly(cx - r, cy - dir * r * 0.2, cx + r, cy - dir * r * 0.2, cx, cy + dir * r * 1.1));
            g.fill(new Rectangle2D.Double(cx - r * 0.3, dir > 0 ? cy - r * 1.2 : cy + r * 0.2, r * 0.6, r));
        } else {
            g.fill(poly(cx - r, cy - r * 0.3, cx + r, cy - r * 0.3, cx, cy - r * 1.4));
            g.fill(poly(cx - r, cy + r * 0.3, cx + r, cy + r * 0.3, cx, cy + r * 1.4));
        }
        g.dispose();
        return im;
    }

    static BufferedImage sideArrowSym(int w, int h, int dir) {
        BufferedImage im = symCanvas(w, h);
        Graphics2D g = g(im);
        double cx = w / 2.0, cy = h / 2.0, r = w * 0.22;
        g.fill(poly(cx + dir * r, cy, cx - dir * r * 0.4, cy - r, cx - dir * r * 0.4, cy + r));
        g.dispose();
        return im;
    }

    static BufferedImage sizeSym(int w, int h, double k) {
        BufferedImage im = symCanvas(w, h);
        Graphics2D g = g(im);
        double cx = w / 2.0, cy = h / 2.0, r = w * k;
        g.setStroke(stroke(B * 0.05));
        g.draw(new Rectangle2D.Double(cx - r, cy - r, 2 * r, 2 * r));
        g.dispose();
        return im;
    }

    static BufferedImage dualSym(int w, int h, boolean dual) {
        BufferedImage im = symCanvas(w, h);
        Graphics2D g = g(im);
        double cx = w / 2.0, cy = h / 2.0, r = w * 0.13;
        g.setStroke(stroke(B * 0.045));
        if (dual) {
            g.draw(new Rectangle2D.Double(cx - r, cy - r * 3, 2 * r, 2 * r));
            g.draw(new Rectangle2D.Double(cx - r, cy + r, 2 * r, 2 * r));
        } else g.draw(new Rectangle2D.Double(cx - r, cy - r, 2 * r, 2 * r));
        g.dispose();
        return im;
    }

    static BufferedImage mirrorSym(int w, int h) {
        BufferedImage im = symCanvas(w, h);
        Graphics2D g = g(im);
        double cx = w / 2.0, cy = h / 2.0, r = w * 0.2;
        g.fill(poly(cx - 3, cy - r, cx - r, cy, cx - 3, cy + r));
        g.setStroke(stroke(B * 0.035));
        g.draw(poly(cx + 3, cy - r, cx + r, cy, cx + 3, cy + r));
        g.dispose();
        return im;
    }

    static BufferedImage teleSym(int w, int h) {
        BufferedImage im = symCanvas(w, h);
        Graphics2D g = g(im);
        double cx = w / 2.0, cy = h / 2.0, r = w * 0.2;
        g.setStroke(stroke(B * 0.04));
        for (int i = 0; i < 3; i++) g.draw(new Ellipse2D.Double(cx - r * (1 - i * 0.3), cy - r * (1 - i * 0.3), 2 * r * (1 - i * 0.3), 2 * r * (1 - i * 0.3)));
        g.dispose();
        return im;
    }

    static BufferedImage flagSym(int w, int h) {
        BufferedImage im = symCanvas(w, h);
        Graphics2D g = g(im);
        double cx = w / 2.0, cy = h / 2.0, r = w * 0.22;
        for (int i = 0; i < 4; i++) for (int j = 0; j < 4; j++) if ((i + j) % 2 == 0)
            g.fill(new Rectangle2D.Double(cx - r + i * r / 2, cy - r + j * r / 2, r / 2, r / 2));
        g.dispose();
        return im;
    }

    // ------------------------------------------------------------------ special & deco
    static void special() {
        int s = 124;
        BufferedImage coin = img(s, s);
        Graphics2D g = g(coin);
        g.fill(new Ellipse2D.Double(4, 4, s - 8, s - 8));
        g.setComposite(java.awt.AlphaComposite.Clear);
        g.setStroke(new BasicStroke(5));
        g.draw(new Ellipse2D.Double(16, 16, s - 32, s - 32));
        g.fill(star(s / 2.0, s / 2.0, s * 0.24, s * 0.11, 4, 0));
        g.setComposite(java.awt.AlphaComposite.SrcOver);
        g.fill(star(s / 2.0, s / 2.0, s * 0.16, s * 0.07, 4, 0));
        g.dispose();
        main.put("coin", coin);
        BufferedImage flag = img(B, 2 * B);
        g = g(flag);
        g.fill(new Rectangle2D.Double(B * 0.2, B * 0.2, B * 0.08, B * 1.8));
        g.fill(poly(B * 0.28, B * 0.2, B * 0.9, B * 0.45, B * 0.28, B * 0.7));
        g.dispose();
        main.put("flag", flag);
        main.put("flag_g", glowOf(flag, 1.5));
        BufferedImage sp = img(B, B);
        g = g(sp);
        g.setStroke(stroke(6));
        g.draw(new Rectangle2D.Double(8, 8, B - 16, B - 16));
        g.fill(poly(B * 0.35, B * 0.28, B * 0.72, B * 0.5, B * 0.35, B * 0.72));
        g.dispose();
        main.put("startpos", sp);
    }

    static void deco() {
        decoItem("d_chain", new Painter() { public void paint(Graphics2D g, double s) {
            g.setStroke(stroke(s * 0.06));
            g.draw(new RoundRectangle2D.Double(s * 0.32, s * 0.02, s * 0.36, s * 0.52, s * 0.3, s * 0.3));
            g.draw(new RoundRectangle2D.Double(s * 0.32, s * 0.46, s * 0.36, s * 0.52, s * 0.3, s * 0.3)); } });
        decoItem("d_ring", new Painter() { public void paint(Graphics2D g, double s) {
            g.setStroke(stroke(s * 0.07)); g.draw(new Ellipse2D.Double(s * 0.15, s * 0.15, s * 0.7, s * 0.7)); } });
        decoItem("d_diamond", new Painter() { public void paint(Graphics2D g, double s) {
            g.setStroke(stroke(s * 0.06)); g.draw(poly(s / 2, s * 0.1, s * 0.9, s / 2, s / 2, s * 0.9, s * 0.1, s / 2));
            g.fill(poly(s / 2, s * 0.35, s * 0.65, s / 2, s / 2, s * 0.65, s * 0.35, s / 2)); } });
        decoItem("d_arrow", new Painter() { public void paint(Graphics2D g, double s) {
            g.setStroke(stroke(s * 0.08)); g.draw(polyline(s * 0.3, s * 0.2, s * 0.65, s / 2, s * 0.3, s * 0.8)); } });
        decoItem("d_cross", new Painter() { public void paint(Graphics2D g, double s) {
            g.setStroke(stroke(s * 0.08)); g.drawLine((int) (s * .25), (int) (s * .25), (int) (s * .75), (int) (s * .75));
            g.drawLine((int) (s * .75), (int) (s * .25), (int) (s * .25), (int) (s * .75)); } });
        decoItem("d_dots", new Painter() { public void paint(Graphics2D g, double s) {
            for (int i = 0; i < 4; i++) for (int j = 0; j < 4; j++) g.fill(new Ellipse2D.Double(s * (0.14 + i * 0.22), s * (0.14 + j * 0.22), s * 0.08, s * 0.08)); } });
        // beam (1 x 4)
        BufferedImage beam = img(B, 4 * B);
        for (int y = 0; y < 4 * B; y++) for (int x = 0; x < B; x++) {
            double dx = Math.abs(x + .5 - B / 2.0) / (B / 2.0);
            double a = Math.pow(Math.max(0, 1 - dx), 2) * (1 - (double) y / (4 * B)) ;
            beam.setRGB(x, y, ((int) (a * 255) << 24) | 0xffffff);
        }
        main.put("d_beam", beam);
        main.put("d_beam_g", glowOf(beam, 1.5));
        decoItem("d_grass", new Painter() { public void paint(Graphics2D g, double s) {
            g.setStroke(stroke(s * 0.04));
            for (int i = 0; i < 7; i++) { double x = s * (0.1 + i * 0.13); g.draw(polyline(x, s, x + s * 0.05 * ((i % 2) * 2 - 1), s * (0.65 + 0.1 * (i % 3)))); } } });
        decoItem("d_square", new Painter() { public void paint(Graphics2D g, double s) {
            g.setStroke(stroke(s * 0.06)); g.draw(new Rectangle2D.Double(s * 0.2, s * 0.2, s * 0.6, s * 0.6)); } });
        decoItem("d_star", new Painter() { public void paint(Graphics2D g, double s) {
            g.fill(star(s / 2, s / 2, s * 0.42, s * 0.17, 5, 0)); } });
        decoItem("d_tri", new Painter() { public void paint(Graphics2D g, double s) {
            g.setStroke(stroke(s * 0.06)); g.draw(poly(s / 2, s * 0.15, s * 0.85, s * 0.8, s * 0.15, s * 0.8)); } });
        decoItem("d_circle", new Painter() { public void paint(Graphics2D g, double s) {
            g.fill(new Ellipse2D.Double(s * 0.25, s * 0.25, s * 0.5, s * 0.5)); } });
        decoItem("d_wave", new Painter() { public void paint(Graphics2D g, double s) {
            g.setStroke(stroke(s * 0.06));
            Path2D.Double p = new Path2D.Double();
            for (int i = 0; i <= 40; i++) { double x = s * i / 40.0, y = s / 2 + Math.sin(i / 40.0 * Math.PI * 4) * s * 0.18; if (i == 0) p.moveTo(x, y); else p.lineTo(x, y); }
            g.draw(p); } });
        decoItem("d_bars", new Painter() { public void paint(Graphics2D g, double s) {
            for (int i = 0; i < 4; i++) g.fill(new Rectangle2D.Double(s * (0.12 + i * 0.2), s * (0.9 - 0.15 * (i + 1) - 0.15), s * 0.12, s * (0.15 * (i + 1) + 0.15) - s * 0.1)); } });
    }

    static void decoItem(String name, Painter p) {
        BufferedImage im = img(B, B);
        Graphics2D g = g(im);
        p.paint(g, B);
        g.dispose();
        main.put(name, im);
        main.put(name + "_g", glowOf(im, 1.5));
    }

    // ------------------------------------------------------------------ UI icons
    static void ui() {
        int s = 96;
        icon("ic_play", new Painter() { public void paint(Graphics2D g, double s) { g.fill(poly(s * .3, s * .18, s * .82, s * .5, s * .3, s * .82)); } });
        icon("ic_pause", new Painter() { public void paint(Graphics2D g, double s) { g.fill(new RoundRectangle2D.Double(s * .24, s * .18, s * .17, s * .64, 8, 8)); g.fill(new RoundRectangle2D.Double(s * .59, s * .18, s * .17, s * .64, 8, 8)); } });
        icon("ic_stop", new Painter() { public void paint(Graphics2D g, double s) { g.fill(new RoundRectangle2D.Double(s * .22, s * .22, s * .56, s * .56, 10, 10)); } });
        icon("ic_back", new Painter() { public void paint(Graphics2D g, double s) { g.setStroke(stroke(s * .12)); g.draw(polyline(s * .6, s * .18, s * .28, s * .5, s * .6, s * .82)); } });
        icon("ic_prev", new Painter() { public void paint(Graphics2D g, double s) { g.setStroke(stroke(s * .12)); g.draw(polyline(s * .62, s * .15, s * .3, s * .5, s * .62, s * .85)); } });
        icon("ic_next", new Painter() { public void paint(Graphics2D g, double s) { g.setStroke(stroke(s * .12)); g.draw(polyline(s * .38, s * .15, s * .7, s * .5, s * .38, s * .85)); } });
        icon("ic_left", new Painter() { public void paint(Graphics2D g, double s) { g.fill(poly(s * .22, s * .5, s * .7, s * .18, s * .7, s * .82)); } });
        icon("ic_right", new Painter() { public void paint(Graphics2D g, double s) { g.fill(poly(s * .78, s * .5, s * .3, s * .18, s * .3, s * .82)); } });
        icon("ic_up", new Painter() { public void paint(Graphics2D g, double s) { g.fill(poly(s * .5, s * .22, s * .82, s * .7, s * .18, s * .7)); } });
        icon("ic_down", new Painter() { public void paint(Graphics2D g, double s) { g.fill(poly(s * .5, s * .78, s * .82, s * .3, s * .18, s * .3)); } });
        icon("ic_gear", new Painter() { public void paint(Graphics2D g, double s) {
            Area a = new Area(star(s / 2, s / 2, s * .44, s * .34, 8, 0));
            Area c = new Area(new Ellipse2D.Double(s * .14, s * .14, s * .72, s * .72));
            a.add(c);
            a.subtract(new Area(new Ellipse2D.Double(s * .35, s * .35, s * .3, s * .3)));
            g.fill(a); } });
        icon("ic_trophy", new Painter() { public void paint(Graphics2D g, double s) {
            g.fill(new Rectangle2D.Double(s * .28, s * .15, s * .44, s * .12));
            Path2D cup = poly(s * .28, s * .25, s * .72, s * .25, s * .66, s * .5, s * .56, s * .58, s * .44, s * .58, s * .34, s * .5);
            g.fill(cup);
            g.fill(new Rectangle2D.Double(s * .45, s * .56, s * .1, s * .18));
            g.fill(new RoundRectangle2D.Double(s * .3, s * .72, s * .4, s * .1, 6, 6));
            g.setStroke(stroke(s * .06));
            g.draw(new Ellipse2D.Double(s * .14, s * .25, s * .18, s * .2));
            g.draw(new Ellipse2D.Double(s * .68, s * .25, s * .18, s * .2)); } });
        icon("ic_chart", new Painter() { public void paint(Graphics2D g, double s) {
            g.fill(new Rectangle2D.Double(s * .18, s * .55, s * .16, s * .27));
            g.fill(new Rectangle2D.Double(s * .42, s * .35, s * .16, s * .47));
            g.fill(new Rectangle2D.Double(s * .66, s * .18, s * .16, s * .64)); } });
        icon("ic_edit", new Painter() { public void paint(Graphics2D g, double s) {
            g.fill(poly(s * .62, s * .14, s * .86, s * .38, s * .4, s * .84, s * .16, s * .84, s * .16, s * .6));
            g.setComposite(java.awt.AlphaComposite.Clear);
            g.setStroke(stroke(s * .05));
            g.drawLine((int) (s * .54), (int) (s * .24), (int) (s * .76), (int) (s * .46));
            g.setComposite(java.awt.AlphaComposite.SrcOver); } });
        icon("ic_retry", new Painter() { public void paint(Graphics2D g, double s) {
            g.setStroke(new BasicStroke((float) (s * .11), BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND));
            g.draw(new java.awt.geom.Arc2D.Double(s * .2, s * .2, s * .6, s * .6, 60, 280, java.awt.geom.Arc2D.OPEN));
            g.fill(poly(s * .58, s * .06, s * .82, s * .26, s * .52, s * .38)); } });
        icon("ic_menu", new Painter() { public void paint(Graphics2D g, double s) {
            for (int i = 0; i < 3; i++) g.fill(new RoundRectangle2D.Double(s * .18, s * (.22 + i * .22), s * .64, s * .11, 8, 8)); } });
        icon("ic_diamond", new Painter() { public void paint(Graphics2D g, double s) { g.fill(poly(s * .5, s * .1, s * .78, s * .5, s * .5, s * .9, s * .22, s * .5)); } });
        icon("ic_check", new Painter() { public void paint(Graphics2D g, double s) { g.setStroke(stroke(s * .13)); g.draw(polyline(s * .18, s * .52, s * .42, s * .74, s * .82, s * .28)); } });
        icon("ic_x", new Painter() { public void paint(Graphics2D g, double s) { g.setStroke(stroke(s * .13)); g.drawLine((int) (s * .25), (int) (s * .25), (int) (s * .75), (int) (s * .75)); g.drawLine((int) (s * .75), (int) (s * .25), (int) (s * .25), (int) (s * .75)); } });
        icon("ic_lock", new Painter() { public void paint(Graphics2D g, double s) {
            g.fill(new RoundRectangle2D.Double(s * .22, s * .44, s * .56, s * .44, 12, 12));
            g.setStroke(stroke(s * .1));
            g.draw(new java.awt.geom.Arc2D.Double(s * .32, s * .14, s * .36, s * .5, 0, 180, java.awt.geom.Arc2D.OPEN));
            g.drawLine((int) (s * .32), (int) (s * .39), (int) (s * .32), (int) (s * .46));
            g.drawLine((int) (s * .68), (int) (s * .39), (int) (s * .68), (int) (s * .46)); } });
        icon("ic_star", new Painter() { public void paint(Graphics2D g, double s) { g.fill(star(s / 2, s * .53, s * .44, s * .19, 5, 0)); } });
        icon("ic_plus", new Painter() { public void paint(Graphics2D g, double s) { g.setStroke(stroke(s * .13)); g.drawLine((int) (s * .5), (int) (s * .2), (int) (s * .5), (int) (s * .8)); g.drawLine((int) (s * .2), (int) (s * .5), (int) (s * .8), (int) (s * .5)); } });
        icon("ic_minus", new Painter() { public void paint(Graphics2D g, double s) { g.setStroke(stroke(s * .13)); g.drawLine((int) (s * .2), (int) (s * .5), (int) (s * .8), (int) (s * .5)); } });
        icon("ic_trash", new Painter() { public void paint(Graphics2D g, double s) {
            g.fill(new RoundRectangle2D.Double(s * .18, s * .2, s * .64, s * .1, 6, 6));
            g.fill(new Rectangle2D.Double(s * .4, s * .12, s * .2, s * .1));
            g.fill(poly(s * .24, s * .34, s * .76, s * .34, s * .7, s * .86, s * .3, s * .86)); } });
        icon("ic_copy", new Painter() { public void paint(Graphics2D g, double s) {
            g.setStroke(stroke(s * .08));
            g.draw(new RoundRectangle2D.Double(s * .18, s * .18, s * .44, s * .5, 10, 10));
            g.fill(new RoundRectangle2D.Double(s * .38, s * .34, s * .44, s * .5, 10, 10)); } });
        icon("ic_undo", new Painter() { public void paint(Graphics2D g, double s) {
            g.setStroke(stroke(s * .1));
            g.draw(new java.awt.geom.Arc2D.Double(s * .25, s * .3, s * .55, s * .5, 90, -200, java.awt.geom.Arc2D.OPEN));
            g.fill(poly(s * .52, s * .16, s * .52, s * .46, s * .28, s * .31)); } });
        icon("ic_redo", new Painter() { public void paint(Graphics2D g, double s) {
            g.setStroke(stroke(s * .1));
            g.draw(new java.awt.geom.Arc2D.Double(s * .2, s * .3, s * .55, s * .5, 90, 200, java.awt.geom.Arc2D.OPEN));
            g.fill(poly(s * .48, s * .16, s * .48, s * .46, s * .72, s * .31)); } });
        icon("ic_rotl", new Painter() { public void paint(Graphics2D g, double s) {
            g.setStroke(stroke(s * .1));
            g.draw(new java.awt.geom.Arc2D.Double(s * .2, s * .2, s * .6, s * .6, 90, 240, java.awt.geom.Arc2D.OPEN));
            g.fill(poly(s * .38, s * .08, s * .62, s * .2, s * .38, s * .33)); } });
        icon("ic_rotr", new Painter() { public void paint(Graphics2D g, double s) {
            g.setStroke(stroke(s * .1));
            g.draw(new java.awt.geom.Arc2D.Double(s * .2, s * .2, s * .6, s * .6, 90, -240, java.awt.geom.Arc2D.OPEN));
            g.fill(poly(s * .62, s * .08, s * .38, s * .2, s * .62, s * .33)); } });
        icon("ic_flipx", new Painter() { public void paint(Graphics2D g, double s) {
            g.fill(poly(s * .44, s * .2, s * .44, s * .8, s * .12, s * .8));
            g.setStroke(stroke(s * .06)); g.draw(poly(s * .56, s * .2, s * .56, s * .8, s * .88, s * .8)); } });
        icon("ic_flipy", new Painter() { public void paint(Graphics2D g, double s) {
            g.fill(poly(s * .2, s * .44, s * .8, s * .44, s * .8, s * .12));
            g.setStroke(stroke(s * .06)); g.draw(poly(s * .2, s * .56, s * .8, s * .56, s * .8, s * .88)); } });
        icon("ic_zoomin", new Painter() { public void paint(Graphics2D g, double s) {
            g.setStroke(stroke(s * .09)); g.draw(new Ellipse2D.Double(s * .14, s * .14, s * .5, s * .5));
            g.drawLine((int) (s * .58), (int) (s * .58), (int) (s * .84), (int) (s * .84));
            g.drawLine((int) (s * .39), (int) (s * .27), (int) (s * .39), (int) (s * .51)); g.drawLine((int) (s * .27), (int) (s * .39), (int) (s * .51), (int) (s * .39)); } });
        icon("ic_zoomout", new Painter() { public void paint(Graphics2D g, double s) {
            g.setStroke(stroke(s * .09)); g.draw(new Ellipse2D.Double(s * .14, s * .14, s * .5, s * .5));
            g.drawLine((int) (s * .58), (int) (s * .58), (int) (s * .84), (int) (s * .84));
            g.drawLine((int) (s * .27), (int) (s * .39), (int) (s * .51), (int) (s * .39)); } });
        icon("ic_music", new Painter() { public void paint(Graphics2D g, double s) {
            g.fill(new Ellipse2D.Double(s * .16, s * .62, s * .26, s * .2));
            g.fill(new Ellipse2D.Double(s * .56, s * .54, s * .26, s * .2));
            g.setStroke(stroke(s * .08));
            g.draw(polyline(s * .38, s * .72, s * .38, s * .2, s * .78, s * .12, s * .78, s * .64)); } });
        icon("ic_save", new Painter() { public void paint(Graphics2D g, double s) {
            g.fill(poly(s * .16, s * .16, s * .7, s * .16, s * .84, s * .3, s * .84, s * .84, s * .16, s * .84));
            g.setComposite(java.awt.AlphaComposite.Clear);
            g.fill(new Rectangle2D.Double(s * .3, s * .2, s * .34, s * .2));
            g.fill(new Rectangle2D.Double(s * .28, s * .54, s * .44, s * .24));
            g.setComposite(java.awt.AlphaComposite.SrcOver); } });
        icon("ic_grid", new Painter() { public void paint(Graphics2D g, double s) {
            g.setStroke(stroke(s * .06));
            for (int i = 0; i < 4; i++) { double p = s * (.18 + i * .213); g.drawLine((int) p, (int) (s * .18), (int) p, (int) (s * .82)); g.drawLine((int) (s * .18), (int) p, (int) (s * .82), (int) p); } } });
        icon("ic_select", new Painter() { public void paint(Graphics2D g, double s) {
            g.setStroke(new BasicStroke((float) (s * .06), BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND, 1, new float[]{(float) (s * .1), (float) (s * .07)}, 0));
            g.draw(new Rectangle2D.Double(s * .14, s * .14, s * .56, s * .56));
            g.fill(poly(s * .48, s * .48, s * .9, s * .64, s * .72, s * .72, s * .64, s * .9)); } });
        icon("ic_info", new Painter() { public void paint(Graphics2D g, double s) {
            g.fill(new Ellipse2D.Double(s * .42, s * .14, s * .16, s * .16));
            g.fill(new RoundRectangle2D.Double(s * .42, s * .38, s * .16, s * .46, 8, 8)); } });
        icon("ic_person", new Painter() { public void paint(Graphics2D g, double s) {
            g.fill(new RoundRectangle2D.Double(s * .3, s * .12, s * .4, s * .4, 12, 12));
            g.fill(new RoundRectangle2D.Double(s * .18, s * .58, s * .64, s * .3, 24, 24)); } });
        icon("ic_text", new Painter() { public void paint(Graphics2D g, double s) {
            g.fill(new Rectangle2D.Double(s * .2, s * .18, s * .6, s * .12));
            g.fill(new Rectangle2D.Double(s * .44, s * .18, s * .12, s * .64)); } });
        // difficulty badges (original emblems)
        int ds = 160;
        for (int d = 0; d < 7; d++) {
            BufferedImage im = img(ds, ds);
            Graphics2D g = g(im);
            double c = ds / 2.0;
            Shape outer;
            switch (d) {
                case 0: outer = new Ellipse2D.Double(14, 14, ds - 28, ds - 28); break;
                case 1: outer = new Ellipse2D.Double(8, 8, ds - 16, ds - 16); break;
                case 2: outer = poly(c, 6, ds - 6, c, c, ds - 6, 6, c); break;
                case 3: outer = hexagon(c, c, c - 6); break;
                case 4: outer = star(c, c, c - 4, c * 0.82, 8, Math.PI / 8); break;
                case 5: outer = star(c, c, c - 4, c * 0.6, 6, 0); break;
                default: outer = star(c, c, c - 2, c * 0.45, 10, 0); break;
            }
            g.setStroke(new BasicStroke(9, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.draw(outer);
            g.setStroke(new BasicStroke(4));
            g.draw(new Ellipse2D.Double(c - c * 0.36, c - c * 0.36, c * 0.72, c * 0.72));
            // pips for level
            for (int i = 0; i < d; i++) {
                double a = -Math.PI / 2 + (i - (d - 1) / 2.0) * 0.42;
                g.fill(new Ellipse2D.Double(c + Math.cos(a) * c * 0.2 - 5, c + Math.sin(a) * c * 0.2 + c * 0.12 - 5, 10, 10));
            }
            if (d == 0) g.fill(poly(c - 12, c - 16, c + 16, c, c - 12, c + 16));
            g.dispose();
            main.put("diff_" + d, im);
        }
    }

    static void icon(String name, Painter p) {
        BufferedImage im = img(96, 96);
        Graphics2D g = g(im);
        p.paint(g, 96);
        g.dispose();
        main.put(name, im);
    }

    // ------------------------------------------------------------------ player icons (original designs)
    static final int IS = 96;

    /** Each icon = primary mask, secondary mask, and colored overlay (outline + highlights). */
    static void putIcon(String base, Shape primary, Shape secondary, Shape outline, Shape whiteBits, double outlineW) {
        BufferedImage p = img(IS, IS), s = img(IS, IS), o = img(IS, IS);
        Graphics2D g = g(p);
        g.fill(primary);
        g.dispose();
        g = g(s);
        if (secondary != null) g.fill(secondary);
        g.dispose();
        g = g(o);
        g.setColor(DARK);
        g.setStroke(new BasicStroke((float) outlineW, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(outline);
        if (secondary != null) {
            g.setStroke(new BasicStroke((float) (outlineW * 0.55), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.draw(secondary);
        }
        if (whiteBits != null) {
            g.setColor(new Color(255, 255, 255, 230));
            g.fill(whiteBits);
        }
        g.dispose();
        icons.put(base + "_p", p);
        icons.put(base + "_s", s);
        icons.put(base + "_o", o);
    }

    static Shape motif(int k, double cx, double cy, double r) {
        switch (k % 10) {
            case 0: return new Rectangle2D.Double(cx - r, cy - r, 2 * r, 2 * r);
            case 1: return new Ellipse2D.Double(cx - r, cy - r, 2 * r, 2 * r);
            case 2: return poly(cx, cy - r * 1.2, cx + r * 1.2, cy, cx, cy + r * 1.2, cx - r * 1.2, cy);
            case 3: { Area a = new Area(new Rectangle2D.Double(cx - r * 1.2, cy - r * 0.35, r * 2.4, r * 0.7)); a.add(new Area(new Rectangle2D.Double(cx - r * 0.35, cy - r * 1.2, r * 0.7, r * 2.4))); return a; }
            case 4: return star(cx, cy, r * 1.25, r * 0.55, 5, 0);
            case 5: return hexagon(cx, cy, r * 1.15);
            case 6: { Area a = new Area(new Ellipse2D.Double(cx - r * 1.2, cy - r * 1.2, r * 2.4, r * 2.4)); a.subtract(new Area(new Ellipse2D.Double(cx - r * 0.6, cy - r * 0.6, r * 1.2, r * 1.2))); return a; }
            case 7: return poly(cx, cy - r * 1.2, cx + r * 1.1, cy + r * 0.9, cx - r * 1.1, cy + r * 0.9);
            case 8: { Area a = new Area(new Rectangle2D.Double(cx - r * 1.2, cy - r * 1.2, r * 1.0, r * 1.0)); a.add(new Area(new Rectangle2D.Double(cx + r * 0.2, cy + r * 0.2, r * 1.0, r * 1.0))); return a; }
            default: { Area a = new Area(); for (int i = 0; i < 3; i++) a.add(new Area(new Rectangle2D.Double(cx - r * 1.2, cy - r * 1.1 + i * r * 0.8, r * 2.4, r * 0.45))); return a; }
        }
    }

    static Shape eyes(int k, double cx, double cy, double r) {
        Area a = new Area();
        switch (k % 4) {
            case 0: a.add(new Area(new Rectangle2D.Double(cx - r * 1.1, cy - r * 0.35, r * 0.7, r * 0.7))); a.add(new Area(new Rectangle2D.Double(cx + r * 0.4, cy - r * 0.35, r * 0.7, r * 0.7))); break;
            case 1: a.add(new Area(new Ellipse2D.Double(cx - r * 1.1, cy - r * 0.4, r * 0.8, r * 0.8))); a.add(new Area(new Ellipse2D.Double(cx + r * 0.3, cy - r * 0.4, r * 0.8, r * 0.8))); break;
            case 2: a.add(new Area(new Rectangle2D.Double(cx - r * 1.2, cy - r * 0.2, r * 2.4, r * 0.4))); break;
            default: a.add(new Area(poly(cx - r * 1.1, cy - r * 0.4, cx - r * 0.2, cy + r * 0.2, cx - r * 1.1, cy + r * 0.3))); a.add(new Area(poly(cx + r * 1.1, cy - r * 0.4, cx + r * 0.2, cy + r * 0.2, cx + r * 1.1, cy + r * 0.3))); break;
        }
        return a;
    }

    static void playerIcons() {
        double m = 6, sz = IS - 2 * m, c = IS / 2.0;
        // cubes: 16 designs = frame style x motif
        {
            // signature design: rounded body with a forward "vector" chevron and a pulse dot
            Shape body = new RoundRectangle2D.Double(m, m, sz, sz, 30, 30);
            Area sec = new Area(poly(c - sz * 0.30, c - sz * 0.32, c - sz * 0.02, c - sz * 0.32, c + sz * 0.30, c,
                    c - sz * 0.02, c + sz * 0.32, c - sz * 0.30, c + sz * 0.32, c + sz * 0.02, c));
            Shape white = new Ellipse2D.Double(c + sz * 0.22, c - sz * 0.38, sz * 0.14, sz * 0.14);
            putIcon("ic_cube_0", body, sec, body, white, 6);
        }
        for (int i = 1; i < 16; i++) {
            Shape body = i % 3 == 0 ? new Rectangle2D.Double(m, m, sz, sz) : new RoundRectangle2D.Double(m, m, sz, sz, i % 3 == 1 ? 18 : 34, i % 3 == 1 ? 18 : 34);
            Shape sec;
            Shape white = null;
            if (i < 6) {
                sec = motif(i, c, c, sz * 0.2);
                white = i % 2 == 0 ? null : eyes(i, c, c - sz * 0.02, sz * 0.12);
            } else if (i < 11) {
                Area a = new Area(new Rectangle2D.Double(m + sz * 0.14, m + sz * 0.14, sz * 0.72, sz * 0.72));
                a.subtract(new Area(motif(i, c, c, sz * 0.2)));
                sec = a;
                white = i % 2 == 0 ? eyes(i, c, c, sz * 0.1) : null;
            } else {
                Area a = new Area();
                int k = i - 11;
                if (k == 0) { a.add(new Area(new Rectangle2D.Double(m, m, sz / 2, sz / 2))); a.add(new Area(new Rectangle2D.Double(c, c, sz / 2, sz / 2))); }
                else if (k == 1) { a.add(new Area(poly(m, m, m + sz, m, m, m + sz))); }
                else if (k == 2) { for (int j = 0; j < 3; j++) a.add(new Area(new Rectangle2D.Double(m, m + j * sz / 3 + sz / 12, sz, sz / 7))); }
                else if (k == 3) { a.add(new Area(new Ellipse2D.Double(c - sz * 0.32, c - sz * 0.32, sz * 0.64, sz * 0.64))); a.subtract(new Area(new Ellipse2D.Double(c - sz * 0.16, c - sz * 0.16, sz * 0.32, sz * 0.32))); }
                else { a.add(new Area(star(c, c, sz * 0.42, sz * 0.18, 4, Math.PI / 4))); }
                a.intersect(new Area(body));
                sec = a;
                white = eyes(k, c, c - sz * 0.25, sz * 0.08);
            }
            putIcon("ic_cube_" + i, body, sec, body, white, 6);
        }
        // ships: 10 designs (sleek darts, side view facing right)
        for (int i = 0; i < 10; i++) {
            double tail = 8 + (i % 3) * 4, nose = IS - 6;
            Path2D hull;
            switch (i % 5) {
                case 0: hull = poly(tail, c - 22, nose - 26, c - 14, nose, c + 4, nose - 18, c + 22, tail, c + 22, tail + 10, c); break;
                case 1: hull = poly(tail, c - 26, nose - 34, c - 18, nose, c, nose - 34, c + 18, tail, c + 26, tail + 16, c); break;
                case 2: hull = poly(tail, c - 16, c, c - 28, nose, c - 2, nose - 8, c + 14, tail + 4, c + 24); break;
                case 3: hull = poly(tail + 6, c - 30, c + 6, c - 12, nose, c - 4, nose, c + 8, c + 6, c + 14, tail + 6, c + 30, tail, c); break;
                default: hull = poly(tail, c - 12, c - 10, c - 24, nose - 10, c - 10, nose, c + 6, c - 4, c + 22, tail, c + 16); break;
            }
            Area sec = new Area(hull);
            Area stripe;
            if (i < 5) stripe = new Area(new Rectangle2D.Double(tail, c - 4 + (i % 2) * 6, IS, 8));
            else stripe = new Area(poly(c - 6, c - 30, c + 14, c - 30, c - 10, c + 30, c - 30, c + 30));
            sec.intersect(stripe);
            Shape cockpit = new Ellipse2D.Double(c + 6 + (i % 3) * 3, c - 13, 18, 10);
            putIcon("ic_ship_" + i, hull, sec, hull, cockpit, 6);
        }
        // balls: 10 designs
        for (int i = 0; i < 10; i++) {
            Shape body = new Ellipse2D.Double(m, m, sz, sz);
            Area sec = new Area();
            switch (i) {
                case 0: sec.add(new Area(new Ellipse2D.Double(c - sz * 0.25, c - sz * 0.25, sz * 0.5, sz * 0.5))); break;
                case 1: for (int k = 0; k < 4; k++) { Shape r = AffineTransform.getRotateInstance(k * Math.PI / 2, c, c).createTransformedShape(new Rectangle2D.Double(c - 5, m, 10, sz / 2)); sec.add(new Area(r)); } break;
                case 2: sec.add(new Area(new Rectangle2D.Double(m, m, sz / 2, sz))); break;
                case 3: { Area r = new Area(new Ellipse2D.Double(m + 10, m + 10, sz - 20, sz - 20)); r.subtract(new Area(new Ellipse2D.Double(m + 22, m + 22, sz - 44, sz - 44))); sec.add(r); break; }
                case 4: sec.add(new Area(star(c, c, sz * 0.42, sz * 0.2, 6, 0))); break;
                case 5: for (int k = 0; k < 6; k++) { double a = k * Math.PI / 3; sec.add(new Area(new Ellipse2D.Double(c + Math.cos(a) * sz * 0.3 - 8, c + Math.sin(a) * sz * 0.3 - 8, 16, 16))); } break;
                case 6: sec.add(new Area(poly(c, m, c + sz * 0.5, c, c, m + sz, c - sz * 0.5, c))); break;
                case 7: for (int k = 0; k < 3; k++) { Shape r = AffineTransform.getRotateInstance(k * Math.PI * 2 / 3, c, c).createTransformedShape(poly(c, c, c - 14, m, c + 14, m)); sec.add(new Area(r)); } break;
                case 8: sec.add(new Area(new Rectangle2D.Double(m, c - 10, sz, 20))); sec.add(new Area(new Rectangle2D.Double(c - 10, m, 20, sz))); break;
                default: sec.add(new Area(hexagon(c, c, sz * 0.3))); break;
            }
            sec.intersect(new Area(body));
            putIcon("ic_ball_" + i, body, sec, body, i % 3 == 0 ? new Ellipse2D.Double(c - sz * 0.3, c - sz * 0.32, 12, 8) : null, 6);
        }
        // ufos: 8 designs
        for (int i = 0; i < 8; i++) {
            double dw = 30 + (i % 3) * 6, dh = 30 + (i % 2) * 6;
            Area body = new Area(new Ellipse2D.Double(6, c - 6, IS - 12, 26 + (i % 3) * 3));
            Area dome = new Area(new Ellipse2D.Double(c - dw / 2, c - dh + 4, dw, dh * 1.2));
            dome.subtract(new Area(new Rectangle2D.Double(0, c + 2, IS, IS)));
            Area all = new Area(body);
            all.add(dome);
            Area sec = new Area();
            if (i % 2 == 0) sec.add(dome);
            for (int k = 0; k < 4 + (i % 3); k++) {
                double x = 16 + k * (IS - 32) / (3.0 + (i % 3));
                sec.add(new Area(new Ellipse2D.Double(x - 4, c + 4, 8, 8)));
            }
            if (i >= 4) sec.add(new Area(new Rectangle2D.Double(6, c + 12, IS - 12, 4)));
            sec.intersect(all);
            putIcon("ic_ufo_" + i, all, sec, all, new Ellipse2D.Double(c - 8, c - dh + 12, 10, 7), 6);
        }
        // waves: 10 designs (arrowheads pointing right)
        for (int i = 0; i < 10; i++) {
            Path2D body;
            switch (i % 5) {
                case 0: body = poly(10, 14, IS - 8, c, 10, IS - 14, 28, c); break;
                case 1: body = poly(14, 10, IS - 8, c, 14, IS - 10); break;
                case 2: body = poly(8, 20, c, 10, IS - 8, c, c, IS - 10, 8, IS - 20, 24, c); break;
                case 3: body = poly(12, 12, IS - 10, c - 6, IS - 6, c, IS - 10, c + 6, 12, IS - 12, 30, c); break;
                default: body = poly(8, c - 18, c - 8, c - 18, IS - 6, c, c - 8, c + 18, 8, c + 18); break;
            }
            Area sec = new Area(body);
            if (i < 5) sec.intersect(new Area(new Rectangle2D.Double(0, c - 6, IS, 12)));
            else sec.intersect(new Area(new Rectangle2D.Double(0, 0, c, IS)));
            putIcon("ic_wave_" + i, body, sec, body, null, 6);
        }
        // robots (body only; legs drawn at runtime): 6 designs
        for (int i = 0; i < 6; i++) {
            Shape body = i % 2 == 0 ? new RoundRectangle2D.Double(8, 14, IS - 16, IS - 22, 20, 20) : poly(10, 14, IS - 10, 14, IS - 4, c, IS - 10, IS - 8, 10, IS - 8, 4, c);
            Area visor = new Area(new RoundRectangle2D.Double(20, 28 + (i % 3) * 4, IS - 40, 22, 12, 12));
            Area sec = new Area(visor);
            if (i >= 3) sec.add(new Area(new Rectangle2D.Double(c - 6, 2, 12, 16)));
            sec.intersect(new Area(new Rectangle2D.Double(0, 0, IS, IS)));
            Area all = new Area(body);
            if (i >= 3) all.add(new Area(new Rectangle2D.Double(c - 6, 2, 12, 16)));
            putIcon("ic_robot_" + i, all, sec, all, eyes(i, c, 39 + (i % 3) * 4, 12), 6);
        }
        // spiders (body only): 6 designs
        for (int i = 0; i < 6; i++) {
            Area body = new Area(new Ellipse2D.Double(10, 18 + (i % 2) * 4, IS - 20, IS - 34));
            if (i >= 3) body.add(new Area(poly(c - 20, 20, c, 4, c + 20, 20)));
            Area sec = new Area();
            sec.add(new Area(motif(i + 2, c, c + 6, 12)));
            sec.intersect(body);
            putIcon("ic_spider_" + i, body, sec, body, eyes(i + 1, c, c - 8, 11), 6);
        }
        // swings: 6 designs (winged drones)
        for (int i = 0; i < 6; i++) {
            Area body = new Area(new Ellipse2D.Double(c - 20, c - 18, 40, 36));
            Path2D wingL = poly(c - 14, c - 4, 4, c - 26 + i * 3, 10, c + 10);
            Path2D wingR = poly(c + 14, c - 4, IS - 4, c - 26 + i * 3, IS - 10, c + 10);
            Area all = new Area(body);
            all.add(new Area(wingL));
            all.add(new Area(wingR));
            if (i % 2 == 1) all.add(new Area(poly(c - 8, c + 14, c, IS - 6, c + 8, c + 14)));
            Area sec = new Area(wingL);
            sec.add(new Area(wingR));
            if (i >= 3) { sec = new Area(body); }
            putIcon("ic_swing_" + i, all, sec, all, new Ellipse2D.Double(c - 6, c - 8, 12, 9), 6);
        }
    }

    // ------------------------------------------------------------------ packing
    static void pack(LinkedHashMap<String, BufferedImage> imgs, int page, int pw, int ph, String file, StringBuilder idx) throws Exception {
        ArrayList<Map.Entry<String, BufferedImage>> list = new ArrayList<Map.Entry<String, BufferedImage>>(imgs.entrySet());
        Collections.sort(list, new Comparator<Map.Entry<String, BufferedImage>>() {
            public int compare(Map.Entry<String, BufferedImage> a, Map.Entry<String, BufferedImage> b) {
                return b.getValue().getHeight() - a.getValue().getHeight();
            }
        });
        BufferedImage atlas = img(pw, ph);
        Graphics2D g = atlas.createGraphics();
        int pad = 3;
        int x = pad, y = pad, rowH = 0;
        for (Map.Entry<String, BufferedImage> e : list) {
            BufferedImage im = e.getValue();
            int w = im.getWidth(), h = im.getHeight();
            if (x + w + pad > pw) { x = pad; y += rowH + pad; rowH = 0; }
            if (y + h + pad > ph) throw new RuntimeException("atlas page " + page + " full at " + e.getKey());
            g.drawImage(im, x, y, null);
            // extrude edges by one pixel to avoid seams
            idx.append("r ").append(e.getKey()).append(' ').append(page).append(' ').append(x).append(' ').append(y)
                    .append(' ').append(w).append(' ').append(h).append('\n');
            x += w + pad;
            rowH = Math.max(rowH, h);
        }
        g.dispose();
        ImageIO.write(atlas, "png", new File(file));
        System.out.println(file + " used height " + (y + rowH) + "/" + ph);
    }

    // ------------------------------------------------------------------ font
    static String font(String file, int page) throws Exception {
        Font f = Font.createFont(Font.TRUETYPE_FONT, new File("/usr/share/fonts/opentype/inter/Inter-ExtraBold.otf")).deriveFont(54f);
        BufferedImage tmp = img(4, 4);
        Graphics2D tg = g(tmp);
        tg.setFont(f);
        FontMetrics fm = tg.getFontMetrics();
        int asc = fm.getAscent(), desc = fm.getDescent();
        int lineH = asc + desc;
        tg.dispose();
        int pw = 1024, ph = 1024;
        BufferedImage atlas = img(pw, ph);
        Graphics2D ag = atlas.createGraphics();
        StringBuilder sb = new StringBuilder();
        sb.append("font ").append(lineH).append(' ').append(asc).append('\n');
        int x = 2, y = 2, rowH = 0;
        int gp = 12;
        ArrayList<Object[]> glows = new ArrayList<Object[]>();
        for (int c = 32; c < 127; c++) {
            int adv = fm.charWidth(c);
            int w = adv + 2 * gp, h = lineH + 2 * gp;
            BufferedImage gi = img(w, h);
            Graphics2D gg = g(gi);
            gg.setFont(f);
            gg.drawString(String.valueOf((char) c), gp, gp + asc);
            gg.dispose();
            int[] bb = bbox(gi);
            if (bb == null) {
                sb.append("g ").append(c).append(' ').append(page).append(" 0 0 0 0 0 0 ").append(adv).append('\n');
                continue;
            }
            BufferedImage crop = gi.getSubimage(bb[0], bb[1], bb[2] - bb[0], bb[3] - bb[1]);
            int cw = crop.getWidth(), ch = crop.getHeight();
            if (x + cw + 2 > pw) { x = 2; y += rowH + 2; rowH = 0; }
            ag.drawImage(crop, x, y, null);
            sb.append("g ").append(c).append(' ').append(page).append(' ').append(x).append(' ').append(y).append(' ')
                    .append(cw).append(' ').append(ch).append(' ').append(bb[0] - gp).append(' ').append(bb[1] - gp).append(' ').append(adv).append('\n');
            x += cw + 2;
            rowH = Math.max(rowH, ch);
            BufferedImage glow = gain(blur(gi, 5), 1.6f);
            int[] gb = bbox(glow);
            if (gb != null) glows.add(new Object[]{c, glow.getSubimage(gb[0], gb[1], gb[2] - gb[0], gb[3] - gb[1]), gb[0] - gp, gb[1] - gp});
        }
        for (Object[] o : glows) {
            BufferedImage crop = (BufferedImage) o[1];
            int cw = crop.getWidth(), ch = crop.getHeight();
            if (x + cw + 2 > pw) { x = 2; y += rowH + 2; rowH = 0; }
            ag.drawImage(crop, x, y, null);
            sb.append("G ").append(o[0]).append(' ').append(page).append(' ').append(x).append(' ').append(y).append(' ')
                    .append(cw).append(' ').append(ch).append(' ').append(o[2]).append(' ').append(o[3]).append('\n');
            x += cw + 2;
            rowH = Math.max(rowH, ch);
        }
        ag.dispose();
        if (y + rowH > ph) throw new RuntimeException("font atlas overflow");
        ImageIO.write(atlas, "png", new File(file));
        System.out.println(file + " used height " + (y + rowH));
        return sb.toString();
    }

    static int[] bbox(BufferedImage im) {
        int w = im.getWidth(), h = im.getHeight();
        int x0 = w, y0 = h, x1 = -1, y1 = -1;
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            if ((im.getRGB(x, y) >>> 24) > 2) {
                if (x < x0) x0 = x;
                if (y < y0) y0 = y;
                if (x > x1) x1 = x;
                if (y > y1) y1 = y;
            }
        }
        if (x1 < 0) return null;
        return new int[]{x0, y0, x1 + 1, y1 + 1};
    }

    // ------------------------------------------------------------------ launcher icon
    static void launcherIcons(String resDir) throws Exception {
        String[] dirs = {"mipmap-mdpi", "mipmap-hdpi", "mipmap-xhdpi", "mipmap-xxhdpi", "mipmap-xxxhdpi"};
        int[] sizes = {48, 72, 96, 144, 192};
        for (int i = 0; i < dirs.length; i++) {
            int s = sizes[i];
            int S = 512;
            BufferedImage im = img(S, S);
            Graphics2D g = g(im);
            g.setPaint(new java.awt.GradientPaint(0, 0, new Color(30, 20, 80), 0, S, new Color(10, 40, 110)));
            g.fill(new RoundRectangle2D.Double(0, 0, S, S, 110, 110));
            BufferedImage glow = img(S, S);
            Graphics2D gg = g(glow);
            gg.setColor(new Color(58, 232, 255));
            gg.setStroke(new BasicStroke(36));
            gg.draw(new RoundRectangle2D.Double(S * 0.27, S * 0.27, S * 0.46, S * 0.46, 50, 50));
            gg.dispose();
            g.drawImage(gain(blur(glow, 18), 1.8f), 0, 0, null);
            g.setColor(new Color(76, 255, 106));
            g.fill(new RoundRectangle2D.Double(S * 0.27, S * 0.27, S * 0.46, S * 0.46, 50, 50));
            g.setColor(DARK);
            g.setStroke(new BasicStroke(18));
            g.draw(new RoundRectangle2D.Double(S * 0.27, S * 0.27, S * 0.46, S * 0.46, 50, 50));
            g.setColor(new Color(58, 232, 255));
            g.fill(poly(S * 0.5, S * 0.36, S * 0.64, S * 0.5, S * 0.5, S * 0.64, S * 0.36, S * 0.5));
            g.setColor(new Color(255, 255, 255, 220));
            g.fill(new Rectangle2D.Double(S * 0.18, S * 0.8, S * 0.64, S * 0.025));
            g.dispose();
            BufferedImage out = img(s, s);
            Graphics2D og = g(out);
            og.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            og.drawImage(im.getScaledInstance(s, s, java.awt.Image.SCALE_SMOOTH), 0, 0, null);
            og.dispose();
            new File(resDir + "/" + dirs[i]).mkdirs();
            ImageIO.write(out, "png", new File(resDir + "/" + dirs[i] + "/ic_launcher.png"));
        }
    }
}
