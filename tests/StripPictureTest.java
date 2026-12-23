package app.rubanled;

/** Vérifications en Java simple de l'image du ruban envoyée à Binnacle (tests/run.sh). */
public class StripPictureTest {
    private static int failures;

    private static void check(String what, boolean ok) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) failures++;
    }

    private static boolean all(int[] a, int v) { for (int x : a) if (x != v) return false; return true; }
    private static boolean dark(int[] a) { for (int x : a) if (x >>> 24 != 0) return false; return true; }

    public static void main(String[] args) {
        StripPicture p = new StripPicture();
        p.linked(true);
        check("rien reçu : éteint", dark(p.dashboard()));

        p.sent(Zengge.colour(0, 100, 100));
        check("rouge fixe : 15 segments rouges", p.dashboard().length == 15 && all(p.dashboard(), 0xffff0000));
        p.sent(Zengge.shortColour(240, 100, 100));
        check("commande courte : bleu", all(p.dashboard(), 0xff0000ff));
        p.sent(Zengge.colour(331, 87, 20));
        check("luminosité dans l'alpha, teinte impaire gardée", p.dashboard()[0] >>> 24 == 51
                && (p.dashboard()[0] & 0xff0000) == 0xff0000 && (p.dashboard()[0] & 0xff) > 0x50);

        int[] v = new int[Zengge.SEGMENTS];
        v[0] = 100;                      // segment 1 : bout DROIT du tableau de bord
        v[17] = 100;                     // segments 16-20 : visibles nulle part
        p.sent(Zengge.levels(120, 100, v));
        int[] d = p.dashboard();
        check("de gauche à droite : le segment 1 est à droite", d[14] == 0xff00ff00 && d[0] >>> 24 == 0);
        int lit = 0;
        for (int x : d) if (x >>> 24 != 0) lit++;
        check("les segments cachés ne sont pas montrés", lit == 1);

        p.sent(Zengge.power(false));
        check("éteint", dark(p.dashboard()));
        p.sent(Zengge.power(true));
        check("rallumé : l'image d'avant revient", p.dashboard()[14] == 0xff00ff00);
        p.sent(Zengge.QUERY_STATE);
        check("une requête ne change rien", p.dashboard()[14] == 0xff00ff00);
        p.linked(false);
        check("ruban déconnecté : éteint", dark(p.dashboard()));

        p.linked(true);
        Zengge.State s = new Zengge.State();
        s.on = true; s.hasColour = true; s.hue = 120; s.sat = 100; s.val = 100;
        p.reported(s);
        check("couleur annoncée par le ruban", all(p.dashboard(), 0xff00ff00));
        s.on = false;
        p.reported(s);
        check("le ruban s'annonce éteint", dark(p.dashboard()));
        if (failures > 0) { System.out.println(failures + " échec(s)"); System.exit(1); }
    }
}
