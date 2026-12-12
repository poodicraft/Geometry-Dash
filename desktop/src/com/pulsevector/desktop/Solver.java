package com.pulsevector.desktop;

import com.pulsevector.core.game.Level;
import com.pulsevector.core.game.ObjDef;
import com.pulsevector.core.game.Player;
import com.pulsevector.core.game.World;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;

/**
 * Proves levels completable: a beam search over input decisions (hold / release, and for
 * platformer levels left / right) using world snapshots. Replays the found input sequence
 * from a fresh reset to verify determinism.
 */
public final class Solver {
    public static final class Result {
        public boolean ok;
        public float maxX;
        public int coins;
        public byte[] inputs;
        public int stepTicks;
        public float time;
        public String toString() {
            return (ok ? "OK" : "FAIL") + " maxX=" + String.format("%.1f", maxX) + " coins=" + Integer.bitCount(coins) + " t=" + String.format("%.1f", time);
        }
    }

    static final class Node {
        World.Snapshot s;
        int id;       // index into history
        int action;
        int coins;
        float x;
    }

    public int stepTicks = 6;
    public int cap = 120;
    public boolean wantCoins = true;
    public float maxTime = 240f;

    // history of decisions for path reconstruction
    private int[] parent = new int[1 << 16];
    private byte[] act = new byte[1 << 16];
    private int hist;

    private int addHist(int p, int a) {
        if (hist == parent.length) {
            parent = java.util.Arrays.copyOf(parent, hist * 2);
            act = java.util.Arrays.copyOf(act, hist * 2);
        }
        parent[hist] = p;
        act[hist] = (byte) a;
        return hist++;
    }

    public Result solve(Level level) {
        World w = new World(level);
        w.reset(-1);
        hist = 0;
        int[] actions;
        if (level.platformer) actions = new int[]{1 << 2, (1 << 2) | 1, 0, 1, 2 << 2, (2 << 2) | 1};
        else if (level.twoPlayer) actions = new int[]{0, 1, 2, 3};
        else actions = new int[]{0, 1};
        ArrayList<Node> beam = new ArrayList<Node>();
        Node root = new Node();
        root.s = w.snapshot();
        root.id = -1;
        root.action = 0;
        beam.add(root);
        Result res = new Result();
        res.stepTicks = stepTicks;
        float maxX = 0;
        Node best = null;
        int bestCoins = -1;
        while (!beam.isEmpty()) {
            HashMap<String, Node> next = new HashMap<String, Node>();
            for (Node nd : beam) {
                for (int a : actions) {
                    w.restore(nd.s, false);
                    applyLive(w, nd.action, a);
                    boolean done = false;
                    for (int t = 0; t < stepTicks; t++) {
                        w.tick();
                        if (w.dead || w.complete) break;
                    }
                    if (w.dead) continue;
                    int coins = coinMask(w);
                    float px = w.p1.x;
                    if (px > maxX) maxX = px;
                    if (w.complete) {
                        int id = addHist(nd.id, a);
                        int c = Integer.bitCount(coins);
                        if (c > bestCoins) {
                            bestCoins = c;
                            best = new Node();
                            best.id = id;
                            best.coins = coins;
                            res.time = w.time;
                        }
                        done = true;
                        continue;
                    }
                    if (w.time > maxTime) continue;
                    String key = key(w, a, coins, level.platformer);
                    if (next.containsKey(key)) continue;
                    Node c = new Node();
                    c.s = w.snapshot();
                    c.id = addHist(nd.id, a);
                    c.action = a;
                    c.coins = coins;
                    c.x = px;
                    next.put(key, c);
                }
            }
            if (best != null && (!wantCoins || bestCoins >= 3 || next.isEmpty() || allBelow(next, bestCoins))) break;
            beam = prune(new ArrayList<Node>(next.values()), level.platformer);
        }
        res.maxX = maxX;
        if (best != null) {
            res.ok = true;
            res.coins = best.coins;
            ArrayList<Byte> seq = new ArrayList<Byte>();
            for (int id = best.id; id >= 0; id = parent[id]) seq.add(act[id]);
            Collections.reverse(seq);
            res.inputs = new byte[seq.size()];
            for (int i = 0; i < seq.size(); i++) res.inputs[i] = seq.get(i);
        }
        return res;
    }

    private static boolean allBelow(HashMap<String, Node> m, int coins) {
        for (Node n : m.values()) if (Integer.bitCount(n.coins) > coins) return false;
        return true;
    }

    /** Applies decision a (given the previous decision) to the world's input state. */
    static void apply(World w, int prev, int a) {
        boolean h1 = (a & 1) != 0, h2 = (a & 2) != 0;
        boolean p1prev = (prev & 1) != 0, p2prev = (prev & 2) != 0;
        if (w.level.twoPlayer) {
            hold(w, 0, h1, p1prev);
            hold(w, 1, h2, p2prev);
        } else hold(w, 0, h1, p1prev);
        int mv = (a >> 2) & 3;
        w.setMove(mv == 1 ? 1 : (mv == 2 ? -1 : 0));
    }

    private static void hold(World w, int pl, boolean h, boolean wasHeld) {
        if (h && !wasHeld) w.press(pl);
        else if (!h) w.release(pl);
        else {
            // continued hold: restore() cleared the flag; re-set without buffering a new press
            if (w.level.twoPlayer) {
                Player p = pl == 1 ? w.p2 : w.p1;
                if (p != null) p.holding = true;
            } else {
                w.p1.holding = true;
                if (w.p2 != null) w.p2.holding = true;
            }
        }
    }

    static int coinMask(World w) {
        int m = 0;
        for (int i = 0; i < w.n; i++) if (w.def[i].kind == ObjDef.COIN && (w.used[i] & 3) != 0) m |= 1 << i % 31;
        return m;
    }

    private String key(World w, int a, int coins, boolean plat) {
        StringBuilder b = new StringBuilder();
        b.append(a & 3).append('|').append(coins).append('|');
        pk(b, w.p1, plat);
        if (w.p2 != null && w.dual) {
            b.append('/');
            pk(b, w.p2, plat);
        }
        b.append(w.dual ? 'D' : 'S').append(w.mirror ? 'M' : 'N');
        return b.toString();
    }

    private static void pk(StringBuilder b, Player p, boolean plat) {
        b.append(Math.round(p.y * 16)).append(',').append(Math.round(p.vy * 2)).append(',').append(p.mode)
                .append(p.flipped ? 'f' : 'n').append(p.mini ? 'm' : 'b').append(p.grounded ? 'g' : 'a')
                .append(p.dir).append(p.speed).append(p.dashing ? 'd' : '-').append(p.robotBoosting ? 'r' : '-');
        b.append(',').append(Math.round(p.x * (plat ? 4 : 8)));
        if (plat) b.append(',').append(Math.round(p.vx));
    }

    private ArrayList<Node> prune(ArrayList<Node> nodes, boolean plat) {
        if (nodes.size() <= cap) return nodes;
        if (plat) {
            Collections.sort(nodes, new Comparator<Node>() {
                public int compare(Node a, Node b) {
                    int c = Integer.bitCount(b.coins) - Integer.bitCount(a.coins);
                    if (c != 0 && wantCoins) return c;
                    return Float.compare(b.x, a.x);
                }
            });
            ArrayList<Node> out = new ArrayList<Node>(nodes.subList(0, cap * 2 / 3));
            // keep some diversity from the rest
            java.util.Random r = new java.util.Random(nodes.size());
            for (int i = 0; i < cap / 3; i++) out.add(nodes.get(cap * 2 / 3 + r.nextInt(nodes.size() - cap * 2 / 3)));
            return out;
        }
        // stratify by coins first (keep those with more coins), then by y
        Collections.sort(nodes, new Comparator<Node>() {
            public int compare(Node a, Node b) {
                int c = Integer.bitCount(b.coins) - Integer.bitCount(a.coins);
                if (c != 0 && wantCoins) return c;
                return Float.compare(a.s.y, b.s.y);
            }
        });
        ArrayList<Node> out = new ArrayList<Node>(cap);
        int keepTop = 0;
        if (wantCoins) {
            int top = Integer.bitCount(nodes.get(0).coins);
            ArrayList<Node> topGroup = new ArrayList<Node>();
            for (Node n : nodes) if (Integer.bitCount(n.coins) == top) topGroup.add(n);
            if (topGroup.size() < nodes.size()) {
                ArrayList<Node> a = strat(topGroup, cap / 2);
                out.addAll(a);
                keepTop = a.size();
                ArrayList<Node> rest = new ArrayList<Node>(nodes.subList(topGroup.size(), nodes.size()));
                Collections.sort(rest, new Comparator<Node>() {
                    public int compare(Node a1, Node b1) { return Float.compare(a1.s.y, b1.s.y); }
                });
                out.addAll(strat(rest, cap - keepTop));
                return out;
            }
        }
        return strat(nodes, cap);
    }

    private static ArrayList<Node> strat(ArrayList<Node> sorted, int k) {
        if (sorted.size() <= k) return new ArrayList<Node>(sorted);
        ArrayList<Node> out = new ArrayList<Node>(k);
        for (int i = 0; i < k; i++) out.add(sorted.get((int) ((long) i * (sorted.size() - 1) / Math.max(1, k - 1))));
        return out;
    }

    /** Replays inputs from a fresh world; returns true if the level completes. */
    public static boolean replay(Level level, Result r) {
        World w = new World(level);
        w.reset(-1);
        int prev = 0;
        for (byte a : r.inputs) {
            applyLive(w, prev, a);
            for (int t = 0; t < r.stepTicks; t++) {
                w.tick();
                if (w.dead || w.complete) break;
            }
            prev = a;
            if (w.dead) {
                System.out.println("  replay died at x=" + w.p1.x);
                return false;
            }
            if (w.complete) return true;
        }
        return w.complete;
    }

    /** Live input (as the game would send it): press on change, release on change. */
    static void applyLive(World w, int prev, int a) {
        if (w.level.twoPlayer) {
            for (int pl = 0; pl < 2; pl++) {
                boolean h = (a & (1 << pl)) != 0, was = (prev & (1 << pl)) != 0;
                if (h && !was) w.press(pl);
                else if (!h && was) w.release(pl);
            }
        } else {
            boolean h = (a & 1) != 0, was = (prev & 1) != 0;
            if (h && !was) w.press(0);
            else if (!h && was) w.release(0);
        }
        int mv = (a >> 2) & 3;
        w.setMove(mv == 1 ? 1 : (mv == 2 ? -1 : 0));
    }
}
