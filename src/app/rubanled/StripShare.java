package app.rubanled;

import android.content.Context;
import android.content.Intent;
import android.os.Handler;

import java.util.Arrays;

/**
 * Tells Binnacle (the owner's fork) what the dashboard strip shows, live: its speed panel draws a
 * line in the same colours (owner, 23 Dec). One way, colours only: a broadcast to Binnacle's package
 * each time the picture changes, as it is written to the strip, and every REPEAT_MS so a Binnacle
 * that has just started catches up. Binnacle takes it only from a holder of PERMISSION, which is
 * this app's own. Link thread only.
 */
final class StripShare {
    static final String ACTION = "app.rubanled.STRIP", EXTRA = "dashboard", TO = "com.xbs.launcher";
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
            ctx.sendBroadcast(new Intent(ACTION).setPackage(TO).putExtra(EXTRA, now)
                    .addFlags(Intent.FLAG_RECEIVER_REGISTERED_ONLY | Intent.FLAG_RECEIVER_FOREGROUND));
        } catch (RuntimeException e) {
            android.util.Log.w("rubanled", "strip not shared: " + e);
        }
    }
}
