package hu.trianglesched.experiments;

import hu.trianglesched.model.Instance;

import java.util.Arrays;
import java.util.Random;

/**
 * Véletlen inputcsaládok a kísérletekhez. Minden család a {@link #generate} hívással, adott
 * véletlenszám-generátorból állít elő egy n elemű inputot, így rögzített seed mellett a kísérlet
 * pontosan megismételhető (a {@link java.util.Random} minden platformon ugyanazt a sorozatot adja).
 *
 * <p>Három csoport:
 * <ul>
 *   <li>általános véletlen inputok ({@link #UNIFORM}, {@link #LOG_UNIFORM}, {@link #GIANT}),</li>
 *   <li>szélsőségesen jó esetek, amelyeken a Greedy bizonyítottan optimális
 *       ({@link #NARROW}, {@link #CONSECUTIVE}),</li>
 *   <li>a szélsőségesen rossz eseteket a {@link NestedConstruction} és a {@link BadInstanceSearch}
 *       állítja elő (ezek nem egyszerű eloszlások).</li>
 * </ul>
 */
public enum InstanceFamily {

    /** Egyenletes eloszlású egész méretek az {1, ..., maxSize} halmazból. */
    UNIFORM("egyenletes", Kind.GENERAL),

    /**
     * Log-egyenletes méretek az [1, maxSize] intervallumból: a nagyságrendek egyenletesen oszlanak
     * el, ezért sok a kis és kevés a nagy munka.
     */
    LOG_UNIFORM("log-egyenletes", Kind.GENERAL),

    /**
     * Egy „óriás" munka és n - 1 kicsi: a kicsik egyenletesek az {1, ..., maxSize} halmazból, az
     * óriás mérete a kicsik összegének 0,8–1,6-szerese. Az irodalom rossz példái ilyen szerkezetűek
     * (a legnagyobb munka hossza közel megegyezik a makespannel), ezért ez a család „nehezebb".
     */
    GIANT("óriás", Kind.GENERAL),

    /**
     * Szűk tartomány: egyenletes méretek a {ceil(maxSize/2), ..., maxSize} halmazból. Itt a bináris
     * fa arány legfeljebb 2, ezért a Greedy bizonyítottan optimális (Dürr et al., 1. tétel).
     */
    NARROW("szűk tartomány", Kind.GOOD),

    /**
     * Egymást követő egészek: {a, a + 1, ..., a + n - 1}, ahol a egyenletes az {1, ..., maxSize}
     * halmazból. A Greedy itt is bizonyítottan optimális (Balogh et al., 4. és 6. állítás).
     */
    CONSECUTIVE("egymást követő", Kind.GOOD);

    public enum Kind {
        GENERAL,
        GOOD
    }

    private final String label;
    private final Kind kind;

    InstanceFamily(String label, Kind kind) {
        this.label = label;
        this.kind = kind;
    }

    /** A család magyar neve (a táblázatokhoz). */
    public String label() {
        return label;
    }

    public Kind kind() {
        return kind;
    }

    /**
     * Egy n elemű input előállítása.
     *
     * @param rnd     véletlenszám-generátor
     * @param n       a munkák száma
     * @param maxSize a méretek felső határa (jelentése családonként eltér, lásd fent)
     */
    public Instance generate(Random rnd, int n, int maxSize) {
        if (n < 1 || maxSize < 2) {
            throw new IllegalArgumentException("n >= 1 és maxSize >= 2 szükséges.");
        }
        double[] p = new double[n];
        switch (this) {
            case UNIFORM -> {
                for (int i = 0; i < n; i++) {
                    p[i] = 1 + rnd.nextInt(maxSize);
                }
            }
            case LOG_UNIFORM -> {
                double logMax = Math.log(maxSize + 1.0);
                for (int i = 0; i < n; i++) {
                    long v = (long) Math.floor(Math.exp(rnd.nextDouble() * logMax));
                    p[i] = Math.min(maxSize, Math.max(1, v));
                }
            }
            case GIANT -> {
                double sum = 0;
                double largestSmall = 0;
                for (int i = 1; i < n; i++) {
                    p[i] = 1 + rnd.nextInt(maxSize);
                    sum += p[i];
                    largestSmall = Math.max(largestSmall, p[i]);
                }
                double factor = 0.8 + 0.8 * rnd.nextDouble();
                p[0] = Math.max(Math.max(1, largestSmall), Math.rint(sum * factor));
            }
            case NARROW -> {
                int low = (maxSize + 1) / 2;
                for (int i = 0; i < n; i++) {
                    p[i] = low + rnd.nextInt(maxSize - low + 1);
                }
            }
            case CONSECUTIVE -> {
                int a = 1 + rnd.nextInt(maxSize);
                for (int i = 0; i < n; i++) {
                    p[i] = a + i;
                }
            }
            default -> throw new IllegalStateException();
        }
        return new Instance(p);
    }

    /** Család keresése a parancssori nevéből (pl. "uniform", "log", "giant", "narrow", "consecutive"). */
    public static InstanceFamily parse(String name) {
        String s = name.trim().toLowerCase().replace('-', '_');
        return switch (s) {
            case "uniform", "egyenletes" -> UNIFORM;
            case "log", "loguniform", "log_uniform" -> LOG_UNIFORM;
            case "giant", "orias" -> GIANT;
            case "narrow", "szuk" -> NARROW;
            case "consecutive", "egymast_koveto" -> CONSECUTIVE;
            default -> throw new IllegalArgumentException("Ismeretlen inputcsalád: " + name + " (lehetőségek: "
                    + Arrays.toString(values()).toLowerCase() + ")");
        };
    }
}
