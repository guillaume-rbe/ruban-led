package app.rubanled;

/** Vérifications en Java simple des ordres reçus de Binnacle (tests/run.sh). */
public class StripOrderTest {
    private static int failures;

    private static void check(String what, boolean ok) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) failures++;
    }

    private static StripOrder of(int... a) { return StripOrder.read(a); }

    public static void main(String[] args) {
        StripOrder c = of(1, 205, 90);
        check("couleur", c != null && c.what == StripOrder.COLOUR && c.a == 205 && c.b == 90);
        check("luminosité", of(2, 60, 0).a == 60);
        check("allumer, éteindre", of(3, 1, 0).a == 1 && of(3, 0, 0).a == 0);
        check("animation à l'arrêt", of(4, 0, 0).what == StripOrder.HOLD);
        check("teinte hors du cercle : refusée", of(1, 360, 90) == null && of(1, -1, 90) == null && of(1, 0, 101) == null);
        check("luminosité hors de 1-100 : refusée", of(2, 0, 0) == null && of(2, 101, 0) == null);
        check("ni oui ni non : refusé", of(3, 2, 0) == null && of(4, -1, 0) == null);
        check("ordre inconnu ou abîmé : refusé", of(9, 1, 1) == null && of(0, 1, 1) == null && of(1, 2) == null && StripOrder.read(null) == null);
        if (failures > 0) { System.out.println(failures + " failed"); System.exit(1); }
    }
}
