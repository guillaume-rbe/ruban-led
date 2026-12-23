package app.rubanled;

/**
 * An order from Binnacle's LED strip page (owner, 23 Dec): {what, a, b}. Only these four, checked
 * here before LedService does anything with them; anything else is refused. Pure, tested on the JVM
 * (tests/). The numbers are Binnacle's StripControls.
 */
final class StripOrder {
    /** Steady colour (a hue 0-359, b saturation 0-100), brightness (a 1-100), on or off, the animation at a stop. */
    static final int COLOUR = 1, PCT = 2, ON = 3, HOLD = 4;

    final int what, a, b;

    private StripOrder(int what, int a, int b) { this.what = what; this.a = a; this.b = b; }

    /** The order, or null when it isn't one. */
    static StripOrder read(int[] o) {
        if (o == null || o.length != 3) return null;
        boolean ok = o[0] == COLOUR ? in(o[1], 0, 359) && in(o[2], 0, 100)
            : o[0] == PCT ? in(o[1], 1, 100)
            : (o[0] == ON || o[0] == HOLD) && in(o[1], 0, 1);
        return ok ? new StripOrder(o[0], o[1], o[2]) : null;
    }

    private static boolean in(int v, int lo, int hi) { return v >= lo && v <= hi; }
}
