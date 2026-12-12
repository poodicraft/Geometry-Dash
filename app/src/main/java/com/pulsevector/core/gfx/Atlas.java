package com.pulsevector.core.gfx;

import java.util.HashMap;

/** Named regions across several texture pages, loaded from a text index. */
public final class Atlas {
    private final HashMap<String, Region> regions = new HashMap<String, Region>();
    public final String[] pageFiles;
    public final int[] pageW, pageH;
    private Region white;
    /** Names requested but not present (debug aid for tooling). */
    public final java.util.HashSet<String> missing = new java.util.HashSet<String>();

    /**
     * Format:
     * page index file width height
     * r name page x y w h
     */
    public Atlas(String index) {
        String[] lines = index.split("\n");
        int pages = 0;
        for (String l : lines) if (l.startsWith("page ")) pages++;
        pageFiles = new String[pages];
        pageW = new int[pages];
        pageH = new int[pages];
        for (String l : lines) {
            l = l.trim();
            if (l.length() == 0) continue;
            String[] p = l.split(" ");
            if (p[0].equals("page")) {
                int i = Integer.parseInt(p[1]);
                pageFiles[i] = p[2];
                pageW[i] = Integer.parseInt(p[3]);
                pageH[i] = Integer.parseInt(p[4]);
            }
        }
        for (String l : lines) {
            l = l.trim();
            if (!l.startsWith("r ")) continue;
            String[] p = l.split(" ");
            int page = Integer.parseInt(p[2]);
            int x = Integer.parseInt(p[3]), y = Integer.parseInt(p[4]);
            int w = Integer.parseInt(p[5]), h = Integer.parseInt(p[6]);
            float pw = pageW[page], ph = pageH[page];
            // Inset by half a texel to avoid bleeding with bilinear filtering.
            Region r = new Region(p[1], page, (x + .5f) / pw, (y + .5f) / ph, (x + w - .5f) / pw, (y + h - .5f) / ph, w, h);
            regions.put(p[1], r);
        }
        white = regions.get("white");
    }

    public Region get(String name) {
        Region r = regions.get(name);
        if (r == null) {
            missing.add(name);
            r = white;
        }
        return r;
    }

    public boolean has(String name) { return regions.containsKey(name); }

    public Region white() { return white; }
}
