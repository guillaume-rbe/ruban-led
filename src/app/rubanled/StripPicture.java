package app.rubanled;

/**
 * What the dashboard part of the strip is showing, worked out from the commands written to it
 * (Zengge) and, when none is running, from what it reports. Pure, tested on the JVM (tests/).
 * The doors show segments 1-10 of the same signal; this is only the dashboard's 15.
 */
final class StripPicture {
    /** Segments seen on the dashboard: 1 at its right end, 15 at its left end. */
    static final int N = 15;

    private final int[] hue = new int[N], sat = new int[N], val = new int[N];
    private boolean on = true, linked;

    void linked(boolean yes) { linked = yes; }
    boolean linked() { return linked; }
    boolean on() { return on; }

    /** A command as written to the strip (unwrapped). Queries and unknown commands change nothing. */
    void sent(byte[] c) {
        int a = c.length > 0 ? c[0] & 0xff : 0, b = c.length > 1 ? c[1] & 0xff : 0;
        if (a == 0x3b && b == 0x23) on = true;
        else if (a == 0x3b && b == 0x24) on = false;
        else if (a == 0x3b && b == 0xa1 && c.length >= 5) fill((c[2] & 0xff) << 1, c[3] & 0xff, c[4] & 0xff);
        else if (a == 0xe1 && c.length >= 7 + N * 4) {
            for (int i = 0; i < N; i++) {
                int o = 7 + i * 4, s = c[o + 2] & 0xff;
                hue[i] = ((c[o + 1] & 0xff) << 1) | (s >> 7);
                sat[i] = s & 0x7f;
                val[i] = c[o + 3] & 0xff;
            }
        }
    }

    /** What the strip says it shows (its first segment): only while no picture is being sent. */
    void reported(Zengge.State s) {
        on = s.on;
        if (s.hasColour) fill(s.hue, s.sat, s.val);
    }

    private void fill(int h, int s, int v) {
        for (int i = 0; i < N; i++) { hue[i] = h; sat[i] = s; val[i] = v; }
    }

    /** The dashboard from left to right: the colour at full light, its brightness in the alpha (0 = dark). */
    int[] dashboard() {
        int[] out = new int[N];
        for (int i = 0; i < N; i++) {
            int j = N - 1 - i, v = linked && on ? Math.min(100, val[j]) : 0;
            out[i] = (Math.round(v * 2.55f) << 24) | rgb(hue[j], Math.min(100, sat[j]) / 100f);
        }
        return out;
    }

    private static int rgb(int h, float s) {
        float x = (h % 360) / 60f, lo = 1 - s;
        float r = channel(x), g = channel(x - 2), b = channel(x - 4);
        return (Math.round(255 * (lo + s * r)) << 16) | (Math.round(255 * (lo + s * g)) << 8) | Math.round(255 * (lo + s * b));
    }

    /** One channel's share of the hue circle, its peak at x = 0 (six steps round). */
    private static float channel(float x) {
        float d = Math.abs(x) % 6;
        if (d > 3) d = 6 - d;
        return Math.max(0, Math.min(1, 2 - d));
    }
}
