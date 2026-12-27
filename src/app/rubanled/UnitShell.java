package app.rubanled;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;

/**
 * Runs one of a FIXED set of shell commands on the dash itself, through its own ADB daemon on
 * 127.0.0.1:5555 (network ADB kept on since 12 Nov, persist.adb.tcp.port = 5555, and not
 * authenticated on this unit), as the shell user. Adapted from Binnacle's LocalShell (GPL-3.0).
 *
 * Only the commands in {@link Command} can run: nothing comes from outside the app, an update is
 * the only way to change them. None touches the car, the MCU or the CAN app. Blocking: call off
 * the rules' thread.
 */
final class UnitShell {
    /** Marker every command echoes last, only if the steps before it succeeded. */
    static final String OK = "RUBAN_OK";

    enum Command {
        /**
         * What the dash has now, for the log: location mode (0 off, 1 GPS only, 2 network only,
         * 3 high accuracy), providers, and the screen in front (to name the popup if it still shows).
         */
        STATE("echo mode=$(settings get secure location_mode) fournisseurs=$(settings get secure location_providers_allowed)"
            // 2>/dev/null: grep -m1 closes the pipe early and dumpsys says "Broken pipe" (0.20 log)
            + " devant=$(dumpsys activity activities 2>/dev/null | grep -m1 mResumedActivity | sed 's/.* u0 //; s/ .*//'); echo " + OK),
        /**
         * Owner, 22 Nov: Google's "Find My Device" popup at every start ("L'accès à la position de
         * l'appareil étant désactivé…", Fermer / Activer la localisation) comes from location being
         * off. 0.19-0.23 used network-only mode (2) without GPS, but the dash has no network
         * provider: no provider left at all, which is location off for every app, and the popup
         * stayed (journal of 23 Nov, 17:36). Device-only mode (1, GPS provider) instead: location
         * is on, no Google accuracy consent, and with no GPS module plugged in nothing runs.
         * Undo: LOCATION_MODE with the old mode.
         */
        LOCATION_DEVICE_ONLY("settings put secure location_mode 1 && settings put secure location_providers_allowed +gps && echo " + OK),
        /**
         * Journal of 29 Nov: at a cold start the firmware has location off (mode 0) for a moment,
         * Find My Device opens its popup then, and the mode is back on (3, then 1 by the app) when
         * the app starts: the popup stays in front (28 Nov 20:18, still there 45 s later). If
         * Google's LocationOffWarningActivity is the screen in front, Back closes it (location is
         * on by then, nothing is lost). Prints "fermee" when it did.
         */
        CLOSE_LOCATION_POPUP("a=$(dumpsys activity activities 2>/dev/null | grep -m1 mResumedActivity);"
            + " case \"$a\" in *LocationOffWarningActivity*) input keyevent 4; echo fermee;; esac; echo " + OK),
        /**
         * Starts one of the app's two fixed root scripts (%s: "switch", BinnacleSwitch, or "tesla",
         * TeslaCalls; written by the app in its own files folder), detached from this ADB connection.
         * 1.3: the old state goes first and the marker comes only once the script has written its new
         * one: before, the connection could close (and kill it) before it had even started, and a
         * state left by an earlier run was read as this one's. ADB must be root ({@link #startScript}).
         */
        SCRIPT_START("[ $(id -u) = 0 ] || exit 1; D=/data/local/tmp/ruban-%s; rm -f $D/state;"
            + " nohup setsid sh /data/data/app.rubanled/files/switch/%s.sh %r </dev/null >/dev/null 2>&1 &"
            + " i=0; while [ $i -lt 20 ]; do [ -s /data/local/tmp/ruban-%s/state ] && { echo " + OK + "; exit 0; }; sleep 0.5; i=$((i+1)); done; echo pas de démarrage"),
        /** Who ADB's shell is: uid=0 is root. */
        WHOAMI("echo uid=$(id -u); echo " + OK),
        /** TeslaCalls: the state of its script, the overlay as Android has it, and the end of the log. */
        TESLA_STATUS("echo etat=$(cat /data/local/tmp/ruban-tesla/state 2>/dev/null) monte=$(grep -c '/product/overlay ' /proc/mounts)"
            + " actif=$(cmd overlay list com.android.bluetooth | grep -c '\\[x\\] app.binnacle.overlay.bluetooth');"
            + " tail -n 1 /data/local/tmp/ruban-tesla/log 2>/dev/null; echo " + OK),
        /** Android's own restart, two seconds later: the trial of TeslaCalls is only in memory, so it goes. */
        RESTART("(nohup sh -c 'sleep 2; svc power reboot' </dev/null >/dev/null 2>&1 &); sleep 1; echo " + OK),
        /** The switch's state (running, done, fail) on the first line, then the end of its log. */
        SWITCH_STATUS("cat /data/local/tmp/ruban-switch/state 2>/dev/null; tail -n 8 /data/local/tmp/ruban-switch/log 2>/dev/null; echo " + OK),
        /** Puts back the mode read before the first change (%d: 0-3 only, checked in run). */
        LOCATION_MODE("settings put secure location_mode %d && echo " + OK);

        final String shell;
        Command(String shell) { this.shell = shell; }
    }

    /** LOCATION_MODE with its mode: only 0-3, never other text. */
    static String run(Command cmd, int mode) throws IOException {
        if (cmd != Command.LOCATION_MODE || mode < 0 || mode > 3) throw new IOException("commande refusée");
        return run(cmd.shell.replace("%d", Integer.toString(mode)));
    }

    static String run(Command cmd) throws IOException {
        if (cmd == Command.LOCATION_MODE || cmd == Command.SCRIPT_START) throw new IOException("commande refusée");
        return run(cmd.shell);
    }

    /** The app's two root scripts. */
    enum Script { SWITCH("switch"), TESLA("tesla"); final String name; Script(String n) { name = n; } }

    /**
     * Runs one of the two scripts as root. The A007 has no su (its build is userdebug): ADB itself is
     * restarted as root, what `adb root` does from a computer. The script puts it back as it was when it
     * ends (its argument "rendre"), unless ADB was root already.
     */
    static synchronized void startScript(Script script) throws IOException {
        boolean was = run(Command.WHOAMI).equals("uid=0");
        if (!was) {
            restartAdb("root:");
            awaitRoot();
        }
        run(Command.SCRIPT_START.shell.replace("%s", script.name).replace("%r", was ? "" : "rendre"));
    }

    /** ADB's own "root:" request; it answers, then restarts, so the link may just drop. */
    private static void restartAdb(String service) throws IOException {
        String said;
        try {
            said = exchange(service);
        } catch (java.io.EOFException | java.net.SocketException e) {
            return;                       // restarting already: awaitRoot tells
        }
        if (said.contains("cannot")) throw new IOException("root refusé par l'écran : " + said);
    }

    private static void awaitRoot() throws IOException {
        String last = "";
        for (int i = 0; i < 20; i++) {
            try {
                Thread.sleep(500);
                if (run(Command.WHOAMI).equals("uid=0")) return;
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IOException("interrompu");
            } catch (IOException e) {
                last = " (" + e.getMessage() + ")";     // ADB is restarting
            }
        }
        throw new IOException("l'écran n'a pas donné les droits root" + last);
    }

    private static final int A_CNXN = 0x4e584e43, A_OPEN = 0x4e45504f, A_OKAY = 0x59414b4f,
            A_CLSE = 0x45534c43, A_WRTE = 0x45545257, A_AUTH = 0x48545541;
    private static final int VERSION = 0x01000000, MAX_DATA = 4096, LOCAL_ID = 1;
    private static final int PORT = 5555, TIMEOUT_MS = 10000;
    /** A whole command gets at most 30 s and 16 KB of output. */
    private static final long DEADLINE_MS = 30000;
    private static final int MAX_OUTPUT = 16 * 1024;

    private UnitShell() {}

    /** Runs one of the commands above and returns its output (without the marker); throws if it didn't succeed. */
    private static String run(String shell) throws IOException {
        String text = exchange("shell:" + shell);
        if (!text.endsWith(OK)) throw new IOException(text.isEmpty() ? "pas de réponse du shell" : text);
        return text.substring(0, text.length() - OK.length()).trim();
    }

    /** One ADB service on the dash, and all it answers. Only this class's fixed texts get here. */
    private static String exchange(String service) throws IOException {
        long deadline = android.os.SystemClock.elapsedRealtime() + DEADLINE_MS;
        try (Socket s = new Socket()) {
            s.connect(new InetSocketAddress("127.0.0.1", PORT), 3000);
            s.setSoTimeout(TIMEOUT_MS);
            OutputStream out = s.getOutputStream();
            InputStream in = s.getInputStream();

            send(out, A_CNXN, VERSION, MAX_DATA, "host::\0".getBytes(StandardCharsets.US_ASCII));
            Msg m = read(s, in, deadline);
            if (m.cmd == A_AUTH) throw new IOException("l'ADB de l'écran demande une clé");
            if (m.cmd != A_CNXN) throw new IOException("réponse ADB inattendue");

            send(out, A_OPEN, LOCAL_ID, 0, (service + "\0").getBytes(StandardCharsets.UTF_8));
            ByteArrayOutputStream result = new ByteArrayOutputStream();
            int remote = 0;
            while (true) {
                m = read(s, in, deadline);
                if (m.cmd == A_OKAY) { remote = m.arg0; continue; }
                if (m.cmd == A_WRTE) {
                    if (result.size() + m.data.length > MAX_OUTPUT) throw new IOException("trop de sortie");
                    result.write(m.data);
                    send(out, A_OKAY, LOCAL_ID, m.arg0, new byte[0]);
                    continue;
                }
                if (m.cmd == A_CLSE) {
                    send(out, A_CLSE, LOCAL_ID, remote != 0 ? remote : m.arg0, new byte[0]);
                    break;
                }
            }
            return result.toString("UTF-8").trim();
        }
    }

    private static final class Msg { int cmd, arg0, arg1; byte[] data; }

    private static void send(OutputStream out, int cmd, int arg0, int arg1, byte[] data) throws IOException {
        int sum = 0;
        for (byte b : data) sum += b & 0xff;
        ByteBuffer h = ByteBuffer.allocate(24).order(ByteOrder.LITTLE_ENDIAN);
        h.putInt(cmd).putInt(arg0).putInt(arg1).putInt(data.length).putInt(sum).putInt(~cmd);
        out.write(h.array());
        out.write(data);
        out.flush();
    }

    private static Msg read(Socket s, InputStream in, long deadline) throws IOException {
        byte[] head = new byte[24];
        readFully(s, in, head, deadline);
        ByteBuffer h = ByteBuffer.wrap(head).order(ByteOrder.LITTLE_ENDIAN);
        Msg m = new Msg();
        m.cmd = h.getInt();
        m.arg0 = h.getInt();
        m.arg1 = h.getInt();
        int len = h.getInt();
        if (len < 0 || len > MAX_OUTPUT) throw new IOException("message ADB invalide");
        m.data = new byte[len];
        readFully(s, in, m.data, deadline);
        return m;
    }

    private static void readFully(Socket s, InputStream in, byte[] b, long deadline) throws IOException {
        int off = 0;
        while (off < b.length) {
            long left = deadline - android.os.SystemClock.elapsedRealtime();
            if (left <= 0) throw new IOException("le shell a mis trop de temps");
            s.setSoTimeout((int) Math.min(TIMEOUT_MS, left));
            int n = in.read(b, off, b.length - off);
            if (n < 0) throw new java.io.EOFException();
            off += n;
        }
    }
}
