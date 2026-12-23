package app.rubanled;

import android.content.Context;
import android.content.Intent;
import android.os.Handler;

import java.util.Arrays;

/**
 * Tells Binnacle (the owner's fork) what the dashboard strip shows, live: its speed panel draws a
 * line in the same colours, and its LED strip page shows the settings with them (1.2; what that page
 * asks for comes back as a StripOrder, to LedService). A broadcast to Binnacle's package
 * each time the picture changes, as it is written to the strip, and every REPEAT_MS so a Binnacle
 * that has just started catches up. Binnacle takes it only from a holder of PERMISSION, which is
 * this app's own. Link thread only.
 */
final class StripShare {
    static final String ACTION = "app.rubanled.STRIP", EXTRA = "dashboard", CONTROLS = "controls", TO = "com.xbs.launcher";
    private static final long REPEAT_MS = 2000, REPORT_QUIET_MS = 1500;

    private final Context ctx;
    private final Handler h;
    private final StripPicture picture = new StripPicture();
    private int[] last;
    private long lastWriteMs;
    /** The dash's screen is on: nothing is told while the car sleeps. */
    private volatile boolean awake = true;

    StripShare(Context ctx, Handler h) {
        this.ctx = ctx;
        this.h = h;
        h.post(repeat);
    }

    void awake(boolean on) { awake = on; }

    /** hue, sat, brightness now, animation at a stop, night (0 no night mode, 1 day, 2 night), its hours, its brightness. */
    private volatile int[] settings;

    /** The settings, whenever they may have changed (any thread): told at once if they did. */
    void settings(int... now) {
        if (Arrays.equals(now, settings)) return;
        settings = now;
        h.post(new Runnable() { @Override public void run() { tell(true); } });
    }

    /** Whether the strip is connected and lit, then the settings; null before they are known. */
    private int[] controls() {
        int[] s = settings;
        if (s == null) return null;
        int[] out = new int[2 + s.length];
        out[0] = picture.linked() ? 1 : 0;
        out[1] = picture.on() ? 1 : 0;
        System.arraycopy(s, 0, out, 2, s.length);
        return out;
    }

    void linked(boolean yes) { picture.linked(yes); tell(false); }

    void sent(byte[] cmd) {
        lastWriteMs = android.os.SystemClock.elapsedRealtime();
        picture.sent(cmd);
        tell(false);
    }

    /** The strip's own report, once no command has gone out for a moment (it answers each with segment 1 only). */
    void reported(Zengge.State s) {
        if (android.os.SystemClock.elapsedRealtime() - lastWriteMs < REPORT_QUIET_MS) return;
        picture.reported(s);
        tell(false);
    }

    private final Runnable repeat = new Runnable() {
        @Override public void run() {
            tell(true);
            h.postDelayed(this, REPEAT_MS);
        }
    };

    private void tell(boolean again) {
        int[] now = picture.dashboard();
        if (!awake || (!again && Arrays.equals(now, last))) return;
        last = now;
        try {
            ctx.sendBroadcast(new Intent(ACTION).setPackage(TO).putExtra(EXTRA, now).putExtra(CONTROLS, controls())
                    .addFlags(Intent.FLAG_RECEIVER_REGISTERED_ONLY | Intent.FLAG_RECEIVER_FOREGROUND));
        } catch (RuntimeException e) {
            android.util.Log.w("rubanled", "strip not shared: " + e);
        }
    }
}
