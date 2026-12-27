package app.rubanled;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.os.Build;
import android.util.Log;

import java.io.File;
import java.io.FileOutputStream;
import java.security.MessageDigest;
import java.util.HashMap;
import java.util.Map;

/**
 * Ruban LED 1.0 (owner, 20 Dec 2026): replaces lotech's Binnacle and its CarPlay app by the
 * owner's fork (github.com/guillaume-rbe/binnacle), once, on one tap, keeping their data.
 *
 * The fork is signed with the owner's own key, so Android won't install it over lotech's copies:
 * they have to be uninstalled first, which would lose Binnacle's settings and CarPlay's pairing
 * with the iPhone. So, as root through the dash's own ADB (UnitShell), a fixed script: saves both
 * apps' data (shared_prefs, databases, files, no_backup), uninstalls them, installs the fork's
 * CarPlay then Binnacle with their runtime permissions (pm install -g), puts the data back (owned
 * by the new apps), allows Binnacle's overlay, installs and CarPlay's location, makes Binnacle the
 * Home app again and opens it.
 *
 * Downloads only the fork's latest release (fixed URL), checks each APK's size and SHA-256 against
 * its binnacle-update.txt, and that it is the expected package signed with the fork's key
 * (FORK_CERT): nothing else can be installed this way. Only in Park. Nothing touches the car.
 */
final class BinnacleSwitch {
    static final String BINNACLE = "com.xbs.launcher", CARPLAY = "com.shilapi.xcertplay";
    private static final String BASE = "https://github.com/guillaume-rbe/binnacle/releases/latest/download/";
    /** SHA-256 of the fork's signing certificate (~/.android/binnacle-release.jks, alias binnacle). */
    static final String FORK_CERT = "a48e93ee56b77ae765311ffce6762268e960c4dae7b7ab0a6cf9c28e63f951a3";
    /** Where the APKs and the script go (the script, run as root, reads them there). */
    static final String DIR = "switch";
    private static final String LOG = "rubanled";
    private static final long RUN_MAX_MS = 6 * 60_000;

    static volatile String text = "";
    static volatile boolean busy;

    private BinnacleSwitch() {}

    /** lotech's Binnacle or CarPlay is still installed (signed with another key than the fork's). */
    static boolean needed(Context c) {
        return other(c, BINNACLE) || other(c, CARPLAY);
    }

    private static boolean other(Context c, String pkg) {
        try {
            PackageInfo p = c.getPackageManager().getPackageInfo(pkg, signFlag());
            return !FORK_CERT.equals(cert(p));
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    @SuppressWarnings("deprecation")
    private static int signFlag() {
        return Build.VERSION.SDK_INT >= 28 ? PackageManager.GET_SIGNING_CERTIFICATES : PackageManager.GET_SIGNATURES;
    }

    /** SHA-256 of the package's one signing certificate, or "" if it has none or several. */
    @SuppressWarnings("deprecation")
    private static String cert(PackageInfo p) {
        if (p == null) return "";
        Signature[] s = Build.VERSION.SDK_INT >= 28 && p.signingInfo != null
            ? p.signingInfo.getApkContentsSigners() : p.signatures;
        if (s == null || s.length != 1) return "";
        try {
            return hex(MessageDigest.getInstance("SHA-256").digest(s[0].toByteArray()));
        } catch (Exception e) {
            return "";
        }
    }

    /** Starts the switch unless it runs; false if it already runs. */
    static synchronized boolean start(final Context ctx) {
        if (busy) return false;
        busy = true;
        text = "Préparation…";
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    doSwitch(ctx.getApplicationContext());
                } catch (Throwable t) {
                    Log.w(LOG, "Binnacle switch failed", t);
                    text = "Échec : " + t.getMessage() + ". Rien n'a été désinstallé si l'échec vient avant « Remplacement ».";
                } finally {
                    busy = false;
                }
            }
        }, "binnacle-switch").start();
        return true;
    }

    private static void doSwitch(Context ctx) throws Exception {
        int gear = LedService.lastGear;
        if (gear == 1 || gear == 3) throw new Exception("seulement en P");
        Updater dl = new Updater(ctx, null);
        text = "Recherche de ta dernière version de Binnacle…";
        Map<String, String> info = parse(new String(dl.download(BASE + "binnacle-update.txt", "binnacle-update.txt", 4096, null), "UTF-8"));
        File dir = new File(ctx.getFilesDir(), DIR);
        if (!dir.isDirectory() && !dir.mkdirs()) throw new Exception("dossier " + dir);
        fetchApk(ctx, dl, dir, "BinnacleCarPlay.apk", CARPLAY, info.get("carplaySize"), info.get("carplaySha256"), "CarPlay");
        fetchApk(ctx, dl, dir, "Binnacle.apk", BINNACLE, info.get("size"), info.get("sha256"), "Binnacle");
        File script = new File(dir, "switch.sh");
        FileOutputStream out = new FileOutputStream(script);
        try {
            out.write(SCRIPT.getBytes("UTF-8"));
        } finally {
            out.close();
        }
        text = "Remplacement de Binnacle " + info.get("versionName") + " et CarPlay " + info.get("carplayVersionName")
            + " (environ 1 min, l'écran va changer)…";
        UnitShell.startScript(UnitShell.Script.SWITCH);
        long until = System.currentTimeMillis() + RUN_MAX_MS;
        while (System.currentTimeMillis() < until) {
            Thread.sleep(2000);
            String s;
            try {
                s = UnitShell.run(UnitShell.Command.SWITCH_STATUS);
            } catch (Exception e) {
                continue;        // the dash is busy installing: ask again
            }
            String[] lines = s.split("\n");
            String state = lines[0].trim();
            String last = lines[lines.length - 1].trim();
            if ("done".equals(state)) {
                text = "Terminé : ton Binnacle et ton CarPlay sont installés, réglages et appairage gardés. "
                    + "Les prochaines mises à jour se font depuis Binnacle (Avancé → Mises à jour).";
                new File(dir, "Binnacle.apk").delete();
                new File(dir, "BinnacleCarPlay.apk").delete();
                return;
            }
            if ("fail".equals(state)) throw new Exception(last.replaceFirst("^\\S+ ", ""));
            if (lines.length > 1) text = "Remplacement : " + last.replaceFirst("^\\S+ ", "");
        }
        throw new Exception("pas de nouvelles du script depuis 6 min (journal : /data/local/tmp/ruban-switch/log)");
    }

    private static void fetchApk(Context ctx, Updater dl, File dir, String name, String pkg,
                                 String size, String sha, final String label) throws Exception {
        if (size == null || sha == null) throw new Exception("release incomplète (" + name + ")");
        final long expected = Long.parseLong(size.trim());
        byte[] apk = dl.download(BASE + name, name, (int) Math.min(Integer.MAX_VALUE, expected + 1), new Updater.Progress() {
            @Override public void bytes(long done, long total) {
                text = "Téléchargement de " + label + " : " + done / 1024 / 1024 + " / " + expected / 1024 / 1024 + " Mo";
            }
        });
        if (apk.length != expected) throw new Exception(name + " : mauvaise taille");
        if (!hex(MessageDigest.getInstance("SHA-256").digest(apk)).equalsIgnoreCase(sha.trim()))
            throw new Exception(name + " : fichier corrompu");
        File f = new File(dir, name);
        FileOutputStream out = new FileOutputStream(f);
        try {
            out.write(apk);
        } finally {
            out.close();
        }
        PackageInfo p = ctx.getPackageManager().getPackageArchiveInfo(f.getPath(), signFlag());
        if (p == null || !pkg.equals(p.packageName)) { f.delete(); throw new Exception(name + " : pas l'appli attendue"); }
        if (!FORK_CERT.equals(cert(p))) { f.delete(); throw new Exception(name + " : pas signée avec ta clé"); }
    }

    private static Map<String, String> parse(String s) {
        Map<String, String> m = new HashMap<>();
        for (String line : s.split("\n")) {
            int eq = line.indexOf('=');
            if (eq > 0) m.put(line.substring(0, eq).trim(), line.substring(eq + 1).trim());
        }
        return m;
    }

    private static String hex(byte[] b) {
        StringBuilder s = new StringBuilder();
        for (byte x : b) s.append(String.format("%02x", x));
        return s.toString();
    }

    /**
     * Run as root (UnitShell SWITCH_START), detached; writes its state (running, done, fail) and a
     * log to /data/local/tmp/ruban-switch, which SWITCH_STATUS reads. Fixed text, no input.
     */
    static final String SCRIPT = String.join("\n",
        "#!/system/bin/sh",
        "S=/data/data/app.rubanled/files/switch",
        "D=/data/local/tmp/ruban-switch",
        "B=com.xbs.launcher",
        "C=com.shilapi.xcertplay",
        "mkdir -p $D && chmod 755 $D",
        ": > $D/log; chmod 644 $D/log",
        "log() { echo \"$(date +%H:%M:%S) $*\" >> $D/log; }",
        "state() { echo $1 > $D/state; chmod 644 $D/state; }",
        "U=0",
        "fail() { log \"échec : $*\"; [ $U = 1 ] && rollback; state fail; rendre $R; exit 1; }",
        // ADB back to the shell user, only if the app made it root: last, since it may end this script too
        "R=$1; rendre() { [ \"$1\" = rendre ] && { sleep 3; setprop service.adb.root 0; setprop ctl.restart adbd; }; }",
        "state running",
        "log \"début\"",
        "cp $S/Binnacle.apk $S/BinnacleCarPlay.apk $D/ || fail \"copie des APK\"",
        "chmod 644 $D/Binnacle.apk $D/BinnacleCarPlay.apk",
        "cp /data/system/appPowerSaveConfig.xml $D/appPowerSaveConfig.xml 2>/dev/null",
        "save() {",
        "  p=$1; rm -f $D/$p.tar",
        "  [ -d /data/data/$p ] || { log \"$p absent\"; return 0; }",
        "  a=$(pm path $p | sed -n 's/^package://p' | head -n 1); [ -n \"$a\" ] && cp \"$a\" $D/$p.old.apk",
        "  am force-stop $p",
        "  dirs=''; for x in shared_prefs databases files no_backup; do [ -d /data/data/$p/$x ] && dirs=\"$dirs $x\"; done",
        "  [ -n \"$dirs\" ] || return 0",
        "  tar -cf $D/$p.tar -C /data/data/$p $dirs || fail \"sauvegarde de $p\"",
        "  log \"réglages de $p gardés\"",
        "}",
        "save $C; save $B",
        // after an uninstall, a failure puts lotech's apps back with their data
        "rollback() {",
        "  U=0; log \"retour aux applis de lotech\"",
        "  for p in $B $C; do pm path $p >/dev/null 2>&1 && pm uninstall $p >> $D/log 2>&1; done",
        "  for p in $C $B; do [ -f $D/$p.old.apk ] && pm install -r -g $D/$p.old.apk >> $D/log 2>&1 && restore $p; done",
        "  cmd package set-home-activity $B/com.xbs.launcher.MainActivity >> $D/log 2>&1",
        "  am start -a android.intent.action.MAIN -c android.intent.category.HOME >/dev/null 2>&1",
        "}",
        "restore() {",
        "  p=$1; [ -f $D/$p.tar ] || return 0",
        "  am force-stop $p",
        "  u=$(stat -c %u /data/data/$p) || fail \"propriétaire de $p\"",
        "  tar -xf $D/$p.tar -C /data/data/$p || fail \"remise des réglages de $p\"",
        "  for x in shared_prefs databases files no_backup; do [ -d /data/data/$p/$x ] && chown -R $u:$u /data/data/$p/$x; done",
        "  restorecon -R /data/data/$p >/dev/null 2>&1",
        "  log \"réglages de $p remis\"",
        "}",
        "U=1",
        "for p in $B $C; do",
        "  if pm path $p >/dev/null 2>&1; then pm uninstall $p >> $D/log 2>&1 || fail \"désinstallation de $p\"; log \"$p de lotech désinstallé\"; fi",
        "done",
        "pm install -r -g $D/BinnacleCarPlay.apk >> $D/log 2>&1 || fail \"installation de CarPlay\"",
        "log \"ton CarPlay installé\"",
        "pm install -r -g $D/Binnacle.apk >> $D/log 2>&1 || fail \"installation de Binnacle\"",
        "log \"ton Binnacle installé\"",
        "restore $C; restore $B",
        "U=0",
        "appops set $B SYSTEM_ALERT_WINDOW allow",
        "appops set $B REQUEST_INSTALL_PACKAGES allow",
        "appops set --uid $C COARSE_LOCATION allow",
        "if [ -f $D/appPowerSaveConfig.xml ] && ! grep -q $C /data/system/appPowerSaveConfig.xml; then",
        "  cp $D/appPowerSaveConfig.xml /data/system/appPowerSaveConfig.xml && log \"démarrage en arrière-plan de CarPlay remis (pris en compte au prochain redémarrage)\"",
        "fi",
        "cmd package set-home-activity $B/com.xbs.launcher.MainActivity >> $D/log 2>&1 && log \"Binnacle remis en écran d'accueil\"",
        "rm -f $D/Binnacle.apk $D/BinnacleCarPlay.apk $D/$B.tar $D/$C.tar $D/$B.old.apk $D/$C.old.apk",
        "log \"terminé\"",
        "state done",
        "am start -a android.intent.action.MAIN -c android.intent.category.HOME >/dev/null 2>&1",
        "rendre $R",
        "");
}
