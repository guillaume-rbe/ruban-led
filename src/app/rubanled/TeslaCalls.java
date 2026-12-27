package app.rubanled;

import android.content.Context;
import android.util.Log;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;

/**
 * Ruban LED 1.3 (owner, 27 Dec 2026): CarPlay's calls, sound and microphone, in the Tesla over
 * Bluetooth. The dash's Android isn't allowed to present itself to a car as a phone; a small resource
 * overlay (res/raw/bluetooth_tesla, no code in it, built in guillaume-rbe/binnacle a007/bluetooth-tesla)
 * allows it. CarPlay then sends its calls to the car by itself (BluetoothCallRoute).
 *
 * Here only as a trial IN MEMORY: a copy of /product/overlay on a tmpfs is mounted over the original
 * and Android's interface is started again, twice. Nothing is written to the system, so any restart of
 * the dash puts everything back. Only in Park, on one tap. Nothing touches the car, the MCU or CAN.
 */
final class TeslaCalls {
    static volatile String text = "";
    static volatile boolean busy, on;

    private TeslaCalls() {}

    /** Reads where it stands; Android's restart ends the app, so this is also how the result is known. */
    static void refresh() {
        if (busy) return;
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    show(UnitShell.run(UnitShell.Command.TESLA_STATUS));
                } catch (Exception e) {
                    if (!busy) text = "";      // no ADB: nothing to say here
                }
            }
        }, "tesla-status").start();
    }

    private static void show(String s) {
        if (busy) return;
        String[] lines = s.split("\n");
        String last = lines.length > 1 ? lines[lines.length - 1].trim() : "";
        on = lines[0].contains("actif=1") && !lines[0].contains("monte=0");
        if (lines[0].contains("etat=running")) text = "En cours : " + last;
        else if (on) text = "Actif jusqu'au prochain redémarrage de l'écran. Dans la Tesla : déconnecte tesla-screen-bt, "
            + "coupe la connexion automatique de l'iPhone, puis associe l'écran (Binnacle → Applis → Unit → Repair Bluetooth to car).";
        else if (lines[0].contains("etat=fail")) text = last;
        else text = "";
    }

    static synchronized boolean start(final Context ctx) {
        if (busy) return false;
        busy = true;
        text = "Préparation…";
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    int gear = LedService.lastGear;
                    if (gear == 1 || gear == 3) throw new Exception("seulement en P");
                    File dir = new File(ctx.getFilesDir(), BinnacleSwitch.DIR);
                    if (!dir.isDirectory() && !dir.mkdirs()) throw new Exception("dossier " + dir);
                    try (InputStream in = ctx.getResources().openRawResource(R.raw.bluetooth_tesla);
                         FileOutputStream out = new FileOutputStream(new File(dir, "BinnacleBluetooth.apk"))) {
                        byte[] b = new byte[8192];
                        for (int n; (n = in.read(b)) > 0; ) out.write(b, 0, n);
                    }
                    try (FileOutputStream out = new FileOutputStream(new File(dir, "tesla.sh"))) {
                        out.write(SCRIPT.getBytes("UTF-8"));
                    }
                    UnitShell.startScript(UnitShell.Script.TESLA);
                    text = "Lancé : l'écran devient noir deux fois, environ 2 min. Rouvre ensuite Ruban LED pour la suite.";
                    Thread.sleep(6000);
                } catch (Throwable t) {
                    Log.w("rubanled", "Tesla calls", t);
                    text = "Échec : " + t.getMessage() + ". Rien n'a été changé.";
                    try { Thread.sleep(15000); } catch (InterruptedException ignored) { }
                } finally {
                    busy = false;
                }
            }
        }, "tesla-calls").start();
        return true;
    }

    static void restartDash() {
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    UnitShell.run(UnitShell.Command.RESTART);
                } catch (Exception e) {
                    text = "Redémarrage impossible : " + e.getMessage();
                }
            }
        }, "tesla-restart").start();
    }

    /**
     * Run as root (UnitShell.startScript), detached; it outlives Android's interface, which it starts
     * again. Fixed text; NOMS is what the dash's own Bluetooth must have, or nothing is changed.
     */
    static final String SCRIPT = String.join("\n",
        "#!/system/bin/sh",
        "D=/data/local/tmp/ruban-tesla",
        "A=/data/data/app.rubanled/files/switch/BinnacleBluetooth.apk",
        "P=app.binnacle.overlay.bluetooth",
        "M=/mnt/ruban-tesla",
        "NOMS='system_profile_supported_a2dp system_profile_supported_hs_hfp'",
        "R=$1",
        "mkdir -p $D && chmod 755 $D",
        ": > $D/log; chmod 644 $D/log",
        "log() { echo \"$*\" >> $D/log; }",
        "state() { echo $1 > $D/state; chmod 644 $D/state; }",
        "rendre() { [ \"$R\" = rendre ] && { sleep 3; setprop service.adb.root 0; setprop ctl.restart adbd; }; }",
        "fail() { log \"Échec : $*\"; state fail; rendre; exit 1; }",
        "monte() { grep -q '/product/overlay ' /proc/mounts; }",
        "actif() { cmd overlay list com.android.bluetooth | grep -qF \"[x] $P\"; }",
        // Android's interface again; if it isn't back in 5 min, a real restart puts everything back
        "relancer() {",
        "  setprop sys.boot_completed 0; stop; sleep 3; start",
        "  i=0; while [ $i -lt 100 ]; do sleep 3; [ \"$(getprop sys.boot_completed)\" = 1 ] && [ -n \"$(cmd overlay list 2>/dev/null)\" ] && return 0; i=$((i+1)); done",
        "  log \"Échec : Android ne s'est pas relancé, l'écran a été redémarré\"; state fail; sync; reboot; exit 1",
        "}",
        "state running",
        "log \"vérifications\"",
        "monte && actif && { log \"déjà actif\"; state done; rendre; exit 0; }",
        "monte && fail \"un essai précédent est resté à moitié : redémarre l'écran\"",
        "[ \"$(getprop ro.build.version.sdk)\" = 29 ] || fail \"ce n'est pas l'Android attendu, rien n'a été changé\"",
        "B=$(pm path com.android.bluetooth | sed -n 's/^package://p' | head -n 1)",
        "[ -f \"$B\" ] || fail \"Bluetooth de l'écran introuvable, rien n'a été changé\"",
        "for n in $NOMS; do grep -qF $n \"$B\" || fail \"cet écran n'a pas le réglage $n, rien n'a été changé\"; done",
        "mkdir -p $M && mount -t tmpfs -o mode=0755 tmpfs $M || fail \"mémoire, rien n'a été changé\"",
        "cp -a /product/overlay/. $M/ && mkdir -p $M/BinnacleBluetooth && cp $A $M/BinnacleBluetooth/BinnacleBluetooth.apk",
        "cmp -s $A $M/BinnacleBluetooth/BinnacleBluetooth.apk || { umount $M; fail \"copie en mémoire, rien n'a été changé\"; }",
        "chown -R root:root $M; chmod 755 $M $M/BinnacleBluetooth; chmod 644 $M/BinnacleBluetooth/BinnacleBluetooth.apk",
        "chcon -R u:object_r:vendor_overlay_file:s0 $M",
        "mount --bind $M /product/overlay; monte || { umount $M; fail \"mise en place, rien n'a été changé\"; }",
        "log \"Android se relance (1 sur 2)\"",
        "relancer",
        "cmd overlay enable --user 0 $P; actif || fail \"Android refuse le réglage : redémarre l'écran pour revenir comme avant\"",
        "log \"Android se relance (2 sur 2)\"",
        "relancer",
        "actif || fail \"réglage non gardé : redémarre l'écran pour revenir comme avant\"",
        "log \"terminé\"",
        "state done",
        "rendre",
        "");
}
