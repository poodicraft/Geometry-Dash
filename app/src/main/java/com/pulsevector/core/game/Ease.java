package com.pulsevector.core.game;

/** Easing curves for triggers. */
public final class Ease {
    private Ease() {}

    public static final String[] NAMES = {"Linear", "In-Out", "In", "Out", "Elastic", "Bounce", "Expo", "Sine"};

    public static float apply(int type, float t) {
        if (t <= 0) return 0;
        if (t >= 1) return 1;
        switch (type) {
            case 1: return t < .5f ? 2 * t * t : 1 - (float) Math.pow(-2 * t + 2, 2) / 2;
            case 2: return t * t;
            case 3: return 1 - (1 - t) * (1 - t);
            case 4: {
                float c4 = (float) (2 * Math.PI / 3);
                return (float) (Math.pow(2, -10 * t) * Math.sin((t * 10 - 0.75) * c4) + 1);
            }
            case 5: {
                float n1 = 7.5625f, d1 = 2.75f;
                if (t < 1 / d1) return n1 * t * t;
                if (t < 2 / d1) { t -= 1.5f / d1; return n1 * t * t + 0.75f; }
                if (t < 2.5 / d1) { t -= 2.25f / d1; return n1 * t * t + 0.9375f; }
                t -= 2.625f / d1;
                return n1 * t * t + 0.984375f;
            }
            case 6:
                return t < .5f ? (float) Math.pow(2, 20 * t - 10) / 2 : (2 - (float) Math.pow(2, -20 * t + 10)) / 2;
            case 7:
                return (float) (-(Math.cos(Math.PI * t) - 1) / 2);
            default:
                return t;
        }
    }
}
