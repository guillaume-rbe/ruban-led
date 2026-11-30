package app.rubanled;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.Bundle;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.os.Looper;
import android.os.Message;
import android.os.Messenger;
import android.os.Parcel;
import android.util.Log;

/**
 * Door state from the stock CAN app (com.xbs.canapp), READ-ONLY, the same way Binnacle's CanFeed
 * does it: the only binder calls are IMcuService transaction 1 (regPropIdList) and 2
 * (unregPropIdList), for codes 15, 9, 11, 10 and 4. Nothing is ever sent to the MCU or the car.
 *
 * Code 15, key "doorval": 0x80 driver, 0x40 passenger, 0x20 rear right, 0x10 rear left,
 * 0x08 boot, 0x04 frunk. Code 9, keys "leftlight" / "rightlight": the indicators, 1 = lit,
 * 2 = off; they follow the actual flashing; "postlight" = the parking/welcome lights;
 * "chargelight" = charging; "autohandlight" = Auto Hold. Code 11: "jhmail" and
 * "batterylevel" for the battery % ({@link Battery}). (docs/FIELD_MAP.md in Binnacle.)
 */
final class DoorFeed {
    interface Listener {
        void onDoors(int doorval);
        /** Indicator lamps as last reported (each message may carry only some keys). */
        void onIndicators(boolean left, boolean right);
        /** Battery % (-1 unknown) and whether the car is charging (code 9 "chargelight"). */
        void onBattery(int percent, boolean charging);
        void onFeedState(String text);
        /** Code 9 "postlight": the parking / welcome lights (they come on when the car unlocks). */
        void onParkLights(boolean on);
        /** A stop in Drive after driving (stands in for Auto Hold, see stopCheck). */
        void onAutoHold(boolean on);
        /** Code 9 "autodrivermode": Autosteer on / off (Binnacle, verified 28 Oct). */
        void onAutosteer(boolean on);
        /**
         * Code 9 "driverwarning": the Autopilot asks for the wheel (0 none, 1 reminder, 2 more
         * pressing; 1-15 s each in the 28-29 Nov journal). Binnacle's blue attention effect shows
         * while it is not 0 (CentreView.drawAttention). When it changes.
         */
        void onDriverWarning(int level);
        /** Code 11 "gear": 0 Park, 1 Reverse, 3 Drive (Binnacle, verified); when it changes. */
        void onGear(int gear);
        /**
         * Code 4: the closest rear parking sensor (rl, rml, rmr, rr), 1 = closest .. 10, -1 when
         * none sees anything (255 or 0, as Binnacle reads them; 3-6 seen in the car on 23 Nov).
         */
        void onRearSensor(int level);
    }

    /** The codes the rules read: doors, lights, battery, speed (stops in Drive). */
    private static final int[] CODES = {15, 9, 11, 10, 4};
    /**
     * Subscribed: CODES plus the extra ones asked for in the app, for the journal only (0.20:
     * any CAN code can be recorded without a new build). Still read-only.
     */
    private volatile int[] codes = CODES.clone();
    private final Journal journal;
    /** Last journal line per code, so an unchanged message isn't written again. */
    private final java.util.HashMap<Integer, String> lastCan = new java.util.HashMap<>();
    private final java.util.HashMap<Integer, Long> lastCanMs = new java.util.HashMap<>();
    /** An unchanged message is still written this often (to show the feed is alive). */
    private static final long CAN_REPEAT_MS = 60000;

    private static final String TAG = "rubanled";
    private static final String DESCRIPTOR = "com.mcu.iinterface.aidl.IMcuService";
    private static final String SVC_ACTION = "com.xbs.canapp.action.mcuservice";
    private static final String SVC_PKG = "com.xbs.canapp";
    private static final int TX_REGISTER = 1, TX_UNREGISTER = 2;
    private static final int CODE_DOORS = 15, CODE_LIGHTS = 9, CODE_BATTERY = 11, CODE_SPEED = 10,
        CODE_REAR = 4;
    private static final String[] REAR_KEYS = {"rl", "rml", "rmr", "rr"};
    private final int[] rear = {255, 255, 255, 255};
    private int rearClosest = -1;
    private static final long RETRY_MS = 5000;

    private final Context ctx;
    private final Listener listener;
    private final Handler main;
    private final HandlerThread workerThread = new HandlerThread("door-feed");
    private final Handler worker;
    private final Messenger messenger;
    private boolean bound;
    private volatile boolean running;
    private volatile IBinder binder;
    private boolean registered;
    private boolean left, right, charging, park, autosteer;
    private int gear = -1;
    /**
     * The kit's CAN box doesn't send Auto Hold on this Model 3. Its code 9 "autohandlight" is the
     * parking brake (journal of 23 Nov: true in P at start-up and after parking, false from D on,
     * false at every Auto Hold at a light), so it is not read. A stop stands in for Auto Hold:
     * stopped (carspeed 0) in Drive after having driven at STOP_ARM_KMH or more.
     */
    private boolean moved, stopped;
    private int speed = -1;
    /** carspeed at or above this is the CAN box's "not known" (255), never a real speed. */
    static final int SPEED_UNKNOWN = 255;
    private int driverWarning;
    static final int STOP_ARM_KMH = 1;   // any move, like the Auto Hold (tests in the garage: 1-2 km/h)
    /**
     * After a reverse, stops count only once the car has really driven off (owner, 23 Nov: going
     * D / R / D to park, a stop in D started an Auto Hold animation cut 0.3 s later, 16:31:58).
     * Cleared at this speed in D, or in P (a new drive from P arms at STOP_ARM_KMH again).
     */
    static final int MANOEUVRE_ARM_KMH = 15;
    private boolean afterReverse;
    private int percent = -1, jhmail = -1, batterylevel = -1;
    private final Battery battery = new Battery();


    /** A stop in Drive after driving counts as an Auto Hold (see moved / stopped). */
    private void stopCheck() {
        if (gear == 1) afterReverse = true;              // manoeuvring
        if (gear == 0) afterReverse = false;             // parked: the next drive is a new one
        if (gear == 3 && speed >= MANOEUVRE_ARM_KMH) afterReverse = false;
        if (gear == 3 && speed >= (afterReverse ? MANOEUVRE_ARM_KMH : STOP_ARM_KMH)) moved = true;
        if (gear != 3) moved = false;                    // P, R or N: a new drive must start
        boolean now = moved && gear == 3 && speed == 0;
        if (now == stopped) return;
        stopped = now;
        journal.log("CAN", now ? "arrêt en D après avoir roulé (vaut Auto Hold)" : "repart (fin de l'arrêt)");
        listener.onAutoHold(stopped);
    }

    /** looper: where messages and callbacks run (the service's high-priority thread). */
    DoorFeed(Context ctx, Listener listener, Looper looper) {
        this.ctx = ctx.getApplicationContext();
        this.listener = listener;
        journal = Journal.get(ctx);
        main = new Handler(looper);
        workerThread.start();
        worker = new Handler(workerThread.getLooper());
        messenger = new Messenger(new Handler(looper) {
            @Override public void handleMessage(Message msg) {
                if (!running) return;
                try {
                    Bundle b = msg.getData();
                    journalCan(msg.what, b);
                    if (msg.what == CODE_LIGHTS) {
                        left = lit(b, "leftlight", left);
                        right = lit(b, "rightlight", right);
                        DoorFeed.this.listener.onIndicators(left, right);
                        if (b.containsKey("postlight")) {
                            boolean was = park;
                            park = lit(b, "postlight", park);
                            if (park != was) DoorFeed.this.listener.onParkLights(park);
                        }
                        if (b.containsKey("autodrivermode")) {
                            boolean was = autosteer;
                            autosteer = lit(b, "autodrivermode", autosteer);
                            if (autosteer != was) DoorFeed.this.listener.onAutosteer(autosteer);
                        }
                        if (b.containsKey("driverwarning")) {
                            int w = num(b, "driverwarning", driverWarning);
                            if (w != driverWarning) { driverWarning = w; DoorFeed.this.listener.onDriverWarning(w); }
                        }
                        if (b.containsKey("chargelight")) {
                            charging = lit(b, "chargelight", charging);
                            DoorFeed.this.listener.onBattery(percent, charging);
                        }
                        return;
                    }
                    if (msg.what == CODE_SPEED) {
                        if (b.containsKey("carspeed")) {
                            // 255 (0xFF) is "not known": sent by the CAN box while charging at a
                            // Supercharger, in P, and kept until the car moved off (29 Nov,
                            // 11:45-14:42; Binnacle showed 255 km/h). Not a speed: ignored.
                            int v = num(b, "carspeed", speed);
                            if (v >= 0 && v < SPEED_UNKNOWN) {
                                speed = v;
                                stopCheck();
                            }
                        }
                        return;
                    }
                    if (msg.what == CODE_REAR) {
                        int c = -1;
                        for (int i = 0; i < 4; i++) {
                            rear[i] = num(b, REAR_KEYS[i], rear[i]);
                            if (rear[i] > 0 && rear[i] < 255 && (c < 0 || rear[i] < c)) c = rear[i];
                        }
                        if (c != rearClosest) { rearClosest = c; DoorFeed.this.listener.onRearSensor(c); }
                        return;
                    }
                    if (msg.what == CODE_BATTERY) {
                        if (b.containsKey("gear")) {
                            int g = num(b, "gear", gear);
                            if (g != gear) { gear = g; DoorFeed.this.listener.onGear(g); stopCheck(); }
                        }
                        jhmail = num(b, "jhmail", jhmail);
                        batterylevel = num(b, "batterylevel", batterylevel);
                        int p = battery.percent(jhmail, batterylevel, android.os.SystemClock.elapsedRealtime());
                        if (p >= 0) percent = p;
                        DoorFeed.this.listener.onBattery(percent, charging);
                        return;
                    }
                    if (msg.what != CODE_DOORS) return;
                    Object o = b.get("doorval");
                    int v;
                    if (o instanceof Number) v = ((Number) o).intValue();
                    else if (o instanceof String) v = Integer.parseInt(((String) o).trim());
                    else return;
                    DoorFeed.this.listener.onDoors(v);
                } catch (Throwable t) {
                    Log.w(TAG, "bad door message", t);
                }
            }
        });
    }

    private static int num(Bundle b, String k, int def) {
        if (!b.containsKey(k)) return def;
        Object o = b.get(k);
        if (o instanceof Number) return ((Number) o).intValue();
        if (o instanceof String) {
            try { return Math.round(Float.parseFloat(((String) o).trim())); } catch (NumberFormatException e) { return def; }
        }
        return def;
    }

    private static boolean lit(Bundle b, String k, boolean def) {
        if (!b.containsKey(k)) return def;
        Object o = b.get(k);
        if (o instanceof Number) return ((Number) o).intValue() == 1;
        if (o instanceof Boolean) return (Boolean) o;
        if (o instanceof String) return "1".equals(((String) o).trim()) || "true".equalsIgnoreCase(((String) o).trim());
        return def;
    }

    /**
     * Extra codes for the journal, e.g. "2,3,4" or "0-127" (empty: none). Subscribes again if
     * the list changed.
     */
    void setExtraCodes(String spec) {
        java.util.TreeSet<Integer> set = new java.util.TreeSet<>();
        for (int c : CODES) set.add(c);
        if (spec != null) {
            for (String part : spec.split("[,; ]+")) {
                try {
                    if (part.contains("-")) {
                        String[] r = part.split("-");
                        int a = Integer.parseInt(r[0].trim()), z = Integer.parseInt(r[1].trim());
                        for (int c = Math.max(0, a); c <= Math.min(255, z); c++) set.add(c);
                    } else if (!part.trim().isEmpty()) {
                        int c = Integer.parseInt(part.trim());
                        if (c >= 0 && c <= 255) set.add(c);
                    }
                } catch (NumberFormatException ignored) {
                }
            }
        }
        int[] next = new int[set.size()];
        int i = 0;
        for (int c : set) next[i++] = c;
        if (java.util.Arrays.equals(next, codes)) return;
        codes = next;
        journal.log("CAN", "codes suivis : " + set);
        worker.post(new Runnable() {
            @Override public void run() {
                if (!running || binder == null) return;
                unregister();
                register();
            }
        });
    }

    /**
     * Every message, all its fields: changes always, the same again only once a minute. Speed
     * (code 10, every ~70 ms) only when it crosses what the stop rule looks at: 0, STOP_ARM_KMH,
     * MANOEUVRE_ARM_KMH (24 Nov: every speed message made 15 500 of the journal's 22 800 lines).
     */
    private void journalCan(int code, Bundle b) {
        boolean rules = code == CODE_DOORS || code == CODE_LIGHTS || code == CODE_BATTERY || code == CODE_REAR;
        if (!rules && !journal.full()) return;            // code 10 (speed) and extra codes: full journal only
        StringBuilder s = new StringBuilder();
        java.util.TreeSet<String> keys = new java.util.TreeSet<>(b.keySet());
        for (String k : keys) s.append(k).append('=').append(b.get(k)).append(' ');
        String line = s.toString().trim();
        String key = line;
        if (code == CODE_SPEED && b.containsKey("carspeed")) {
            int v = num(b, "carspeed", -1);
            key = "vitesse " + (v >= SPEED_UNKNOWN ? "inconnue" : v <= 0 ? "0" : v < STOP_ARM_KMH ? "<arm" : v < MANOEUVRE_ARM_KMH ? "<manoeuvre" : "haute")
                // the speed-limit sign too, at each change (30 Nov: never more than 110 seen in
                // a week, 0 at 130 on the motorway; a short 130 must not hide in the minute)
                + " limite " + b.get("speedlimit") + " " + b.get("speedlimitsw");
        }
        long now = android.os.SystemClock.elapsedRealtime();
        Long last = lastCanMs.get(code);
        if (key.equals(lastCan.get(code)) && last != null && now - last < CAN_REPEAT_MS) return;
        lastCan.put(code, key);
        lastCanMs.put(code, now);
        journal.log("CAN", code + " " + line);
    }

    void start() {
        if (running) return;
        running = true;
        bind();
    }

    void stop() {
        running = false;
        main.removeCallbacks(retry);
        worker.post(new Runnable() {
            @Override public void run() {
                unregister();
                binder = null;
                workerThread.quitSafely();
            }
        });
        if (bound) {
            try { ctx.unbindService(conn); } catch (Throwable ignored) {}
            bound = false;
        }
    }

    private final ServiceConnection conn = new ServiceConnection() {
        @Override public void onServiceConnected(ComponentName n, final IBinder s) {
            worker.post(new Runnable() {
                @Override public void run() {
                    binder = s;
                    registered = false;
                    register();
                }
            });
        }

        @Override public void onServiceDisconnected(ComponentName n) {
            worker.post(new Runnable() {
                @Override public void run() {
                    binder = null;
                    registered = false;
                }
            });
            listener.onFeedState("App CAN déconnectée, attente…");
        }

        @Override public void onBindingDied(ComponentName n) {
            if (bound) {
                try { ctx.unbindService(conn); } catch (Throwable ignored) {}
                bound = false;
            }
            scheduleRetry();
        }
    };

    private final Runnable retry = new Runnable() {
        @Override public void run() {
            if (!running) return;
            if (!bound) bind();
            else worker.post(new Runnable() {
                @Override public void run() { if (running && !registered && binder != null) register(); }
            });
        }
    };

    private void bind() {
        try {
            bound = ctx.bindService(new Intent(SVC_ACTION).setPackage(SVC_PKG), conn, Context.BIND_AUTO_CREATE);
        } catch (Throwable t) {
            bound = false;
        }
        if (!bound) {
            listener.onFeedState("App CAN introuvable, nouvel essai…");
            scheduleRetry();
        }
    }

    private void scheduleRetry() {
        main.removeCallbacks(retry);
        if (running) main.postDelayed(retry, RETRY_MS);
    }

    private void register() {
        Parcel d = Parcel.obtain();
        try {
            d.writeInterfaceToken(DESCRIPTOR);
            d.writeInt(1);
            messenger.writeToParcel(d, 0);
            d.writeIntArray(codes.clone());
            Parcel r = call(TX_REGISTER, d);
            registered = r != null && r.readInt() != 0;
            if (r != null) r.recycle();
        } catch (Throwable t) {
            registered = false;
        } finally {
            d.recycle();
        }
        final boolean ok = registered;
        main.post(new Runnable() {
            @Override public void run() {
                listener.onFeedState(ok ? "Portes : abonné à l'app CAN" : "App CAN : abonnement refusé, nouvel essai…");
                if (!ok) scheduleRetry();
            }
        });
    }

    private void unregister() {
        if (!registered) return;
        Parcel d = Parcel.obtain();
        try {
            d.writeInterfaceToken(DESCRIPTOR);
            d.writeInt(1);
            messenger.writeToParcel(d, 0);
            Parcel r = call(TX_UNREGISTER, d);
            if (r != null) r.recycle();
        } catch (Throwable ignored) {
        } finally {
            d.recycle();
            registered = false;
        }
    }

    /** The only binder entry point: register / unregister, nothing else. */
    private Parcel call(int txn, Parcel data) {
        if (txn != TX_REGISTER && txn != TX_UNREGISTER) return null;
        IBinder b = binder;
        if (b == null) return null;
        Parcel r = Parcel.obtain();
        try {
            b.transact(txn, data, r, 0);
            r.readException();
            return r;
        } catch (Throwable t) {
            Log.w(TAG, "IMcuService txn " + txn + " failed", t);
            r.recycle();
            return null;
        }
    }
}
