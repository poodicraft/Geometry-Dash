package com.pulsevector.core.save;

import com.pulsevector.core.game.Objs;

import java.util.ArrayList;

/** Unlockable icons/colors, achievements and statistics built on top of SaveData. */
public final class Progress {
    public static final int[] ICON_COUNT = {16, 10, 10, 8, 10, 6, 6, 6};

    public static final int[] PALETTE = {
            0xff4cff6a, 0xff3ae8ff, 0xffffd23a, 0xffff5ad7, 0xffff3b3b, 0xffffa23a, 0xffb07bff, 0xffffffff,
            0xff3a7bff, 0xff7dff3a, 0xffff7aa8, 0xff3affc8, 0xffd8ff3a, 0xffc8c8c8, 0xff8a5aff, 0xffff3a8a,
            0xff1a1a2a, 0xff00a0a0, 0xffa06030, 0xff6a3aff, 0xffffe0a0, 0xff3a3a3a, 0xff20ff20, 0xffff00ff};

    // stats keys
    public static final String S_JUMPS = "st.jumps", S_ATTEMPTS = "st.attempts", S_DEATHS = "st.deaths",
            S_COMPLETED = "st.completed", S_PRACTICE = "st.practice", S_ORBS = "st.orbs", S_PORTALS = "st.portals",
            S_TIME = "st.time", S_PLACED = "st.placed", S_CREATED = "st.created", S_PLAYTESTS = "st.playtests",
            S_CUSTOM_DONE = "st.customdone", S_DISTANCE = "st.distance", S_CHECKPOINTS = "st.checkpoints",
            S_PADS = "st.pads", S_DUAL = "st.dual", S_UNLOCKS = "st.unlocks";

    public static final class Achievement {
        public final String id, title, desc;
        public final String stat;    // stat key or special
        public final int target;
        public final String reward;  // e.g. "cube:5" or "color:12"

        Achievement(String id, String title, String desc, String stat, int target, String reward) {
            this.id = id; this.title = title; this.desc = desc; this.stat = stat; this.target = target; this.reward = reward;
        }
    }

    public static final ArrayList<Achievement> ACH = new ArrayList<Achievement>();

    private static void a(String id, String t, String d, String stat, int target, String reward) {
        ACH.add(new Achievement(id, t, d, stat, target, reward));
    }

    static {
        a("jump1", "First Hop", "Jump 100 times", S_JUMPS, 100, "cube:2");
        a("jump2", "Spring Loaded", "Jump 1,000 times", S_JUMPS, 1000, "cube:6");
        a("jump3", "Gravity Is A Suggestion", "Jump 10,000 times", S_JUMPS, 10000, "cube:12");
        a("att1", "Persistence", "Make 50 attempts", S_ATTEMPTS, 50, "color:8");
        a("att2", "Never Give Up", "Make 500 attempts", S_ATTEMPTS, 500, "ship:4");
        a("att3", "Unstoppable", "Make 2,500 attempts", S_ATTEMPTS, 2500, "wave:6");
        a("done1", "Lift Off", "Complete your first level", S_COMPLETED, 1, "ship:1");
        a("done3", "Getting Good", "Complete 3 levels", S_COMPLETED, 3, "ball:2");
        a("done6", "Seasoned Runner", "Complete 6 levels", S_COMPLETED, 6, "ufo:3");
        a("doneAll", "Pulse Master", "Complete every official level", "special.allLevels", 1, "cube:15");
        a("coin1", "Shiny!", "Collect a secret coin", "special.coins", 1, "color:9");
        a("coin10", "Treasure Hunter", "Collect 10 secret coins", "special.coins", 10, "robot:3");
        a("coinAll", "Coin Collector", "Collect every secret coin", "special.allCoins", 1, "spider:5");
        a("star10", "Rising Star", "Earn 10 stars", "special.stars", 10, "swing:2");
        a("star30", "Constellation", "Earn 30 stars", "special.stars", 30, "color:14");
        a("orb100", "Orb Hopper", "Use 100 orbs", S_ORBS, 100, "ball:5");
        a("orb1000", "Orb Master", "Use 1,000 orbs", S_ORBS, 1000, "ufo:6");
        a("portal50", "Shapeshifter", "Pass through 50 portals", S_PORTALS, 50, "wave:3");
        a("pad100", "Bouncy", "Use 100 jump pads", S_PADS, 100, "robot:2");
        a("practice1", "Practice Makes Perfect", "Complete a level in practice mode", S_PRACTICE, 1, "color:10");
        a("cp100", "Safety First", "Place 100 practice checkpoints", S_CHECKPOINTS, 100, "spider:2");
        a("die100", "Crash Test", "Crash 100 times", S_DEATHS, 100, "color:11");
        a("die1000", "Spectacular Failure", "Crash 1,000 times", S_DEATHS, 1000, "ship:8");
        a("dist5k", "Long Haul", "Travel 5,000 blocks", S_DISTANCE, 5000, "swing:4");
        a("dist50k", "Marathon", "Travel 50,000 blocks", S_DISTANCE, 50000, "cube:14");
        a("time30", "Dedicated", "Play for 30 minutes", S_TIME, 1800, "color:15");
        a("create1", "Architect", "Create a custom level", S_CREATED, 1, "cube:8");
        a("place100", "Builder", "Place 100 objects in the editor", S_PLACED, 100, "ball:7");
        a("place1000", "Master Builder", "Place 1,000 objects in the editor", S_PLACED, 1000, "wave:8");
        a("playtest10", "Quality Assurance", "Playtest 10 times in the editor", S_PLAYTESTS, 10, "ufo:5");
        a("custom1", "Community Spirit", "Complete a custom level", S_CUSTOM_DONE, 1, "robot:5");
        a("dual10", "Seeing Double", "Enter dual mode 10 times", S_DUAL, 10, "swing:5");
    }

    public final SaveData save;
    public final ArrayList<Achievement> newlyUnlocked = new ArrayList<Achievement>();
    public int totalLevels = 10;
    public int totalCoins = 30;
    public String[] officialKeys = new String[0];
    public int[] officialStars = new int[0];

    public Progress(SaveData save) {
        this.save = save;
    }

    // ------------------------------------------------------------------ icons

    /** Unlock requirement text for icon i of a mode (null if unlocked). */
    public String iconRequirement(int mode, int i) {
        if (isIconUnlocked(mode, i)) return null;
        for (Achievement a : ACH) if (a.reward.equals(Objs.MODE_KEYS[mode] + ":" + i)) return "Achievement: " + a.title;
        int stars = starReq(mode, i);
        if (stars > 0) return "Earn " + stars + " stars";
        return "Locked";
    }

    private static int starReq(int mode, int i) {
        // icons not tied to achievements unlock with stars
        if (i == 0) return 0;
        return (i * 3 + mode * 2);
    }

    public boolean isIconUnlocked(int mode, int i) {
        if (i == 0) return true;
        if (save.getB("unlock." + Objs.MODE_KEYS[mode] + ":" + i, false)) return true;
        boolean achLocked = false;
        for (Achievement a : ACH) if (a.reward.equals(Objs.MODE_KEYS[mode] + ":" + i)) achLocked = true;
        if (achLocked) return false;
        return stars() >= starReq(mode, i);
    }

    public boolean isColorUnlocked(int c) {
        if (c < 8) return true;
        if (save.getB("unlock.color:" + c, false)) return true;
        for (Achievement a : ACH) if (a.reward.equals("color:" + c)) return false;
        return stars() >= (c - 6) * 2;
    }

    public String colorRequirement(int c) {
        if (isColorUnlocked(c)) return null;
        for (Achievement a : ACH) if (a.reward.equals("color:" + c)) return "Achievement: " + a.title;
        return "Earn " + ((c - 6) * 2) + " stars";
    }

    public int selectedIcon(int mode) { return save.getI("icon." + Objs.MODE_KEYS[mode], 0); }
    public void setSelectedIcon(int mode, int i) { save.setI("icon." + Objs.MODE_KEYS[mode], i); }
    public int color1() { return PALETTE[Math.max(0, Math.min(PALETTE.length - 1, save.getI("color1", 3)))]; }
    public int color2() { return PALETTE[Math.max(0, Math.min(PALETTE.length - 1, save.getI("color2", 2)))]; }
    public int color1Index() { return save.getI("color1", 3); }
    public int color2Index() { return save.getI("color2", 2); }
    public boolean glow() { return save.getB("glow", true); }
    public int trail() { return save.getI("trail", 0); }

    // ------------------------------------------------------------------ totals
    public int stars() {
        int s = 0;
        for (int i = 0; i < officialKeys.length; i++) if (save.completed(officialKeys[i])) s += officialStars[i];
        return s;
    }

    public int coins() {
        int c = 0;
        for (String k : officialKeys) c += SaveData.bits(save.coinsMask(k));
        return c;
    }

    public int completedOfficial() {
        int c = 0;
        for (String k : officialKeys) if (save.completed(k)) c++;
        return c;
    }

    public int stat(String k) { return save.getI(k, 0); }

    public void addStat(String k, int d) { save.addI(k, d); }

    public long value(Achievement a) {
        if (a.stat.equals("special.coins")) return coins();
        if (a.stat.equals("special.stars")) return stars();
        if (a.stat.equals("special.allLevels")) return completedOfficial() >= officialKeys.length && officialKeys.length > 0 ? 1 : 0;
        if (a.stat.equals("special.allCoins")) return coins() >= totalCoins && totalCoins > 0 ? 1 : 0;
        return save.getL(a.stat, 0);
    }

    public boolean achieved(Achievement a) { return save.getB("ach." + a.id, false); }

    /** Checks all achievements; newly unlocked ones are appended to {@link #newlyUnlocked}. */
    public void checkAchievements() {
        for (Achievement a : ACH) {
            if (achieved(a)) continue;
            if (value(a) >= a.target) {
                save.setB("ach." + a.id, true);
                save.setB("unlock." + a.reward, true);
                newlyUnlocked.add(a);
            }
        }
    }

    public int achievedCount() {
        int c = 0;
        for (Achievement a : ACH) if (achieved(a)) c++;
        return c;
    }
}
