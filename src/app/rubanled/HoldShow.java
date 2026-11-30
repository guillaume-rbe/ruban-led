package app.rubanled;

import java.util.Random;

/**
 * Animations played while the car waits on Auto Hold (owner, 22 Nov), drawn for the dashboard:
 * its 15 segments, segment 1 (index 0) at the right end, 15 at the left end, the middle on
 * segment 8. The doors show segments 1-10 too (same signal, see README), so they follow the right
 * two thirds of the dashboard. Pure maths, no Android calls: one frame every frameMs().
 *
 * Their settings come from Animations (animations.json, 0.28), and so do the recorded ones (kinds
 * after the five built in). Since 0.28 Croisement, Du centre vers les bouts and Scintillement have
 * a dark background (only the moving lights are lit) and Respiration lente goes down to 5 %
 * (owner, 25 Nov, tried in the simulator).
 */
final class HoldShow {
    static final String[] NAMES = {
        "Respiration lente", "Croisement", "Du centre vers les bouts", "Scintillement", "Vague de couleur",
        "Lucioles", "Étoiles filantes", "Gouttes de couleur",
    };
    /** Dashboard segments. */
    static final int N = 15;

    private final int kind;
    private final Random rnd;
    private final Animations a;
    /** Scintillement: each segment's spark (0..1) and whether it is still rising. */
    private final double[] spark = new double[N];
    private final boolean[] rising = new boolean[N];

    /**
     * 0.32 (owner, 30 Nov: more animations, at random): Lucioles, Étoiles filantes and Gouttes de
     * couleur. Each light gets its own random hue around the ambient one (within the file's
     * « ecart »), and always fades in and out (no light switches on at once: no flash).
     * Lucioles: position, speed, age, life (s), hue offset; age < 0: waiting to be born.
     */
    private static final int MAX_LIGHTS = 6;
    private final double[] fp = new double[MAX_LIGHTS], fv = new double[MAX_LIGHTS],
        fage = new double[MAX_LIGHTS], flife = new double[MAX_LIGHTS], fhue = new double[MAX_LIGHTS];
    /** Étoiles filantes and Gouttes: position, direction (+1 left), speed, age, hue offset, in use. */
    private final double[] sp = new double[MAX_LIGHTS], sdir = new double[MAX_LIGHTS],
        sspeed = new double[MAX_LIGHTS], sage = new double[MAX_LIGHTS], shue = new double[MAX_LIGHTS];
    private final boolean[] sOn = new boolean[MAX_LIGHTS];
    private boolean started;
    /** Per segment this frame: level (0..1) and the hue offset of its brightest light. */
    private final double[] lv = new double[N], lh = new double[N];

    HoldShow(int kind, Random rnd, Animations a) {
        this.kind = kind;
        this.rnd = rnd;
        this.a = a;
    }

    long frameMs() {
        return kind >= NAMES.length ? a.recorded.get(kind - NAMES.length).frameMs : a.frameMs;
    }

    /**
     * Frame f in the ambient colour (hue, sat) at brightness pct: one hue, saturation and
     * brightness (0-100) per dashboard segment.
     */
    void frame(int f, int hue, int sat, int pct, int[] hues, int[] sats, int[] vals) {
        double t = f * frameMs() / 1000.0;    // seconds
        int[] rec = kind >= NAMES.length ? recordedFrame(f) : null;
        if (kind >= 5 && kind < NAMES.length) lights(frameMs() / 1000.0);
        for (int i = 0; i < N; i++) {
            double x = (double) i / (N - 1);  // 0 right end .. 1 left end
            double level;
            int h = hue, s = sat;
            if (rec != null) {
                level = rec[i] / 100.0;     // recorded: the level of each segment, in the ambient colour
            } else switch (kind) {
                case 0:   // slow breathing, from full down to breathMin and back
                    level = a.breathMin + (1 - a.breathMin) * (0.5 + 0.5 * Math.cos(2 * Math.PI * t / a.breathS));
                    break;
                case 1: { // one light from each end; they meet in the middle and go on to the other end
                    double p = phase(t, a.crossMoveS, a.crossPauseS) * 1.4 - 0.2;
                    level = Math.max(a.crossBg, Math.min(1, comet(x, p, 1, a.crossTail) + comet(x, 1 - p, -1, a.crossTail)));
                    break;
                }
                case 2: { // a light leaves the middle for each end, again and again
                    double ph = phase(t, a.centreMoveS, a.centrePauseS);
                    double r = ph * 0.7;
                    double glow = Math.exp(-ph * 6) * Math.exp(-sq((x - 0.5) / 0.08));   // the start, in the middle
                    level = Math.max(a.centreBg, Math.min(1, comet(x, 0.5 + r, 1, a.centreTail)
                        + comet(x, 0.5 - r, -1, a.centreTail) + glow));
                    break;
                }
                case 3:   // stars: segments light up at random and fade away (dark between them)
                    if (i == 0) twinkle();
                    level = spark[i] < 0.1 ? a.twinkleBg : a.twinkleBg + (1 - a.twinkleBg) * spark[i];
                    break;
                case 5:   // Lucioles, Étoiles filantes, Gouttes de couleur: see lights()
                case 6:
                case 7:
                    level = lv[i];
                    h = hue + (int) Math.round(lh[i]);
                    s = Math.max(sat, 70);
                    break;
                default:  // the colour shifts back and forth around the ambient one, rolling along
                    h = hue + (int) Math.round(a.waveSwing * Math.sin(2 * Math.PI * (x - t / a.waveS)));
                    s = Math.max(sat, 70);
                    level = 1;
                    break;
            }
            hues[i] = ((h % 360) + 360) % 360;
            sats[i] = s;
            vals[i] = (int) Math.round(pct * level);
        }
    }

    /** A random hue offset within the file's swing for this animation (degrees). */
    private double hueOffset(double swing) {
        return (rnd.nextDouble() * 2 - 1) * swing;
    }

    private static double smooth(double v) {
        v = Math.max(0, Math.min(1, v));
        return v * v * (3 - 2 * v);
    }

    /** Moves the random lights on by dt seconds and fills lv / lh. */
    private void lights(double dt) {
        java.util.Arrays.fill(lv, 0);
        java.util.Arrays.fill(lh, 0);
        if (kind == 5) fireflies(dt);
        else if (kind == 6) shootingStars(dt);
        else drops(dt);
        started = true;
    }

    /** Puts a light's level on segment i, keeping the hue of the brightest one. */
    private void add(int i, double level, double hueOff) {
        if (level <= 0.002) return;
        if (level > lv[i]) lh[i] = hueOff;
        lv[i] = Math.min(1, lv[i] + level);
    }

    /** Lucioles: a few soft lights born at random places, drifting, fading away after a while. */
    private void fireflies(double dt) {
        int n = (int) Math.round(a.fireflyCount);
        for (int k = 0; k < n; k++) {
            if (!started) fage[k] = -rnd.nextDouble() * 1.5;    // not all at once
            fage[k] += dt;
            if (fage[k] < 0) continue;
            if (flife[k] > 0 && fage[k] > flife[k]) {            // gone: born again later, elsewhere
                fage[k] = -(0.3 + rnd.nextDouble() * 1.5);
                flife[k] = 0;
                continue;
            }
            if (flife[k] == 0) {                                 // born
                fp[k] = rnd.nextDouble();
                fv[k] = (rnd.nextDouble() * 2 - 1) * a.fireflySpeed;
                flife[k] = 2.5 + rnd.nextDouble() * 3.5;
                fhue[k] = hueOffset(a.fireflySwing);
                fage[k] = 0;
            }
            // wanders: the speed changes a little at random, and turns back at the ends
            fv[k] += (rnd.nextDouble() * 2 - 1) * a.fireflySpeed * 0.15;
            fv[k] = Math.max(-a.fireflySpeed, Math.min(a.fireflySpeed, fv[k]));
            fp[k] += fv[k] * dt;
            if (fp[k] < 0) { fp[k] = -fp[k]; fv[k] = Math.abs(fv[k]); }
            if (fp[k] > 1) { fp[k] = 2 - fp[k]; fv[k] = -Math.abs(fv[k]); }
            double env = smooth(Math.min(fage[k], flife[k] - fage[k]));   // 1 s in, 1 s out
            for (int i = 0; i < N; i++) {
                double x = (double) i / (N - 1);
                add(i, env * Math.exp(-sq((x - fp[k]) / 0.07)), fhue[k]);
            }
        }
    }

    /** Étoiles filantes: from time to time a light shoots from one end to the other, with a tail. */
    private void shootingStars(double dt) {
        int free = -1;
        for (int k = 0; k < MAX_LIGHTS; k++) if (!sOn[k]) { free = k; break; }
        if (free >= 0 && rnd.nextDouble() < a.starChance) {
            int k = free;
            sOn[k] = true;
            sdir[k] = rnd.nextBoolean() ? 1 : -1;
            sp[k] = sdir[k] > 0 ? -0.05 : 1.05;
            sspeed[k] = a.starSpeed * (0.6 + rnd.nextDouble() * 0.8);
            shue[k] = hueOffset(a.starSwing);
        }
        for (int k = 0; k < MAX_LIGHTS; k++) {
            if (!sOn[k]) continue;
            sp[k] += sdir[k] * sspeed[k] * dt;
            // gone once its tail has left the strip too
            if ((sdir[k] > 0 && sp[k] > 1.6) || (sdir[k] < 0 && sp[k] < -0.6)) { sOn[k] = false; continue; }
            for (int i = 0; i < N; i++) {
                double x = (double) i / (N - 1);
                add(i, comet(x, sp[k], (int) sdir[k], 0.12), shue[k]);
            }
        }
    }

    /** Gouttes de couleur: a drop falls on a random segment and spreads out both ways, fading. */
    private void drops(double dt) {
        int free = -1;
        for (int k = 0; k < MAX_LIGHTS; k++) if (!sOn[k]) { free = k; break; }
        if (free >= 0 && rnd.nextDouble() < a.dropChance) {
            int k = free;
            sOn[k] = true;
            sp[k] = 0.1 + rnd.nextDouble() * 0.8;
            sage[k] = 0;
            shue[k] = hueOffset(a.dropSwing);
        }
        for (int i = 0; i < N; i++) add(i, a.dropBg, 0);
        for (int k = 0; k < MAX_LIGHTS; k++) {
            if (!sOn[k]) continue;
            sage[k] += dt;
            double t = sage[k];
            if (t > 3) { sOn[k] = false; continue; }
            double rise = smooth(t / 0.3);                   // the drop lights up over 0.3 s
            double r = t * 0.35;                             // the ripple: a third of the strip a second
            for (int i = 0; i < N; i++) {
                double x = (double) i / (N - 1), d = Math.abs(x - sp[k]);
                double drop = rise * Math.exp(-t * 2.2) * Math.exp(-sq(d / 0.05));
                double ring = rise * Math.exp(-t * 1.1) * Math.exp(-sq((d - r) / 0.05)) * 0.8;
                add(i, drop + ring, shue[k]);
            }
        }
    }

    /** Recorded animations loop over their frames until the car moves off. */
    private int[] recordedFrame(int f) {
        int[][] frames = a.recorded.get(kind - NAMES.length).frames;
        return frames[f % frames.length];
    }

    /** 0..1 over `move` seconds, then 1 (gone off the end) during `pause`, over and over. */
    private static double phase(double t, double move, double pause) {
        double m = t % (move + pause);
        return Math.min(1, m / move);
    }

    /** A point of light at p moving in direction dir (+1 towards the left end), with a tail. */
    private static double comet(double x, double p, int dir, double tail) {
        double d = (p - x) * dir;              // > 0: behind the head
        if (d < 0) return Math.exp(-sq(d / 0.05));
        return Math.exp(-d / tail);
    }

    private void twinkle() {
        for (int i = 0; i < N; i++) {
            if (rising[i]) {
                spark[i] = Math.min(1, spark[i] + 0.5);
                if (spark[i] >= 1) rising[i] = false;
            } else {
                spark[i] *= a.twinkleDecay;
                if (spark[i] < 0.05 && rnd.nextDouble() < a.twinkleChance) rising[i] = true;
            }
        }
    }

    private static double sq(double v) {
        return v * v;
    }
}
