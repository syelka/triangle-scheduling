package hu.trianglesched.model;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * A háromszög-ütemezési probléma (TS) egy bemenete: pozitív méretek p_1 >= p_2 >= ... >= p_n.
 *
 * <p>A méreteket mindig nemnövekvő sorrendben tároljuk, így a j. munka (0-tól indexelve)
 * a j. legnagyobb. Ez megegyezik Dürr et al. (2018) és Balogh et al. (2024) jelölésével.
 *
 * <p>A méretek {@code double} típusúak, hogy a CPLEX-modell által talált (valós) inputok is
 * kezelhetők legyenek. Egész értékű méreteknél (|p| &lt; 2^53) minden számítás pontos.
 */
public final class Instance {

    private final double[] p;

    public Instance(double... sizes) {
        if (sizes.length == 0) {
            throw new IllegalArgumentException("Az instance nem lehet üres.");
        }
        this.p = sizes.clone();
        for (double v : p) {
            if (!(v > 0) || Double.isInfinite(v)) {
                throw new IllegalArgumentException("Minden méretnek pozitív, véges számnak kell lennie: " + v);
            }
        }
        // csökkenő rendezés
        Arrays.sort(this.p);
        for (int i = 0, j = p.length - 1; i < j; i++, j--) {
            double t = p[i];
            p[i] = p[j];
            p[j] = t;
        }
    }

    public static Instance ofInts(int... sizes) {
        return new Instance(Arrays.stream(sizes).asDoubleStream().toArray());
    }

    /**
     * Szöveges bemenet feldolgozása. Elfogadott formák: {@code "8,3,2,2"}, {@code "8 3 2 2"},
     * és multiplicitással {@code "96,36,24*2,5*12,3*16"} (a {@code x} is használható: {@code 5x12}).
     */
    public static Instance parse(String text) {
        List<Double> values = new ArrayList<>();
        for (String token : text.trim().split("[,;\\s]+")) {
            if (token.isEmpty()) {
                continue;
            }
            String[] parts = token.split("[*xX×]");
            double value = Double.parseDouble(parts[0]);
            int count = parts.length > 1 ? Integer.parseInt(parts[1]) : 1;
            for (int k = 0; k < count; k++) {
                values.add(value);
            }
        }
        return new Instance(values.stream().mapToDouble(Double::doubleValue).toArray());
    }

    /** A munkák száma (n). */
    public int n() {
        return p.length;
    }

    /** A j. legnagyobb méret (0-tól indexelve). */
    public double p(int j) {
        return p[j];
    }

    /** A méretek másolata, csökkenő sorrendben. */
    public double[] sizes() {
        return p.clone();
    }

    public double max() {
        return p[0];
    }

    public double min() {
        return p[p.length - 1];
    }

    public double sum() {
        double s = 0;
        for (double v : p) {
            s += v;
        }
        return s;
    }

    /** Igaz, ha minden méret egész szám. */
    public boolean isIntegral() {
        for (double v : p) {
            if (v != Math.rint(v) || Math.abs(v) > 1e15) {
                return false;
            }
        }
        return true;
    }

    /** A különböző méretek (csökkenő sorrendben). */
    public double[] distinctSizes() {
        return Arrays.stream(p).distinct().toArray();
    }

    /** Minden méret szorzása egy pozitív konstanssal (a közelítési arány skálafüggetlen). */
    public Instance scaled(double factor) {
        double[] q = p.clone();
        for (int i = 0; i < q.length; i++) {
            q[i] *= factor;
        }
        return new Instance(q);
    }

    /**
     * Balogh et al. (2024) epsilon-technikája: minden méretet megszoroz {@code multiplier}-rel,
     * majd az első {@code eps.length} (legnagyobb) elemhez hozzáadja a megfelelő eps értéket.
     * Így az egyenlő hosszúságú rések szétválnak, és a Greedy döntései kikényszeríthetők.
     * A cikk 5. fejezete a (4, 1, 1, 0) eps-értékeket és 1000-es szorzót használja.
     */
    public Instance perturbed(double multiplier, double... eps) {
        double[] q = p.clone();
        for (int i = 0; i < q.length; i++) {
            q[i] = q[i] * multiplier + (i < eps.length ? eps[i] : 0.0);
        }
        return new Instance(q);
    }

    /**
     * Bináris fa arány (Dürr et al. 2018, 2. definíció): R(p) = max_{i=2..n} p_{ceil(i/2)} / p_i
     * (1-től indexelve). Ha R(p) &lt;= 2, a Greedy optimális.
     */
    public double binaryTreeRatio() {
        double r = 1.0;
        for (int i = 2; i <= p.length; i++) {
            int parent = (i + 1) / 2; // ceil(i/2)
            r = Math.max(r, p[parent - 1] / p[i - 1]);
        }
        return r;
    }

    /**
     * Megpróbálja a (pl. CPLEX által talált, valós) inputot egész értékűvé alakítani:
     * p_n-nel normál, majd keres egy legfeljebb {@code maxMultiplier} szorzót, amellyel minden
     * méret {@code tol} pontossággal egész lesz. Ha nincs ilyen, üres eredményt ad.
     */
    public Optional<Instance> integerized(int maxMultiplier, double tol) {
        double base = min();
        for (int k = 1; k <= maxMultiplier; k++) {
            double[] q = new double[p.length];
            boolean ok = true;
            for (int i = 0; i < p.length && ok; i++) {
                double v = p[i] / base * k;
                double r = Math.rint(v);
                if (Math.abs(v - r) > tol * Math.max(1.0, v) || r < 1) {
                    ok = false;
                }
                q[i] = r;
            }
            if (ok) {
                return Optional.of(new Instance(q));
            }
        }
        return Optional.empty();
    }

    /** Tömör szöveges alak multiplicitással, pl. {@code 96, 36, 24*2, 5*12, 3*16}. */
    @Override
    public String toString() {
        StringBuilder sb = new StringBuilder();
        int i = 0;
        while (i < p.length) {
            int j = i;
            while (j < p.length && p[j] == p[i]) {
                j++;
            }
            if (sb.length() > 0) {
                sb.append(", ");
            }
            sb.append(format(p[i]));
            if (j - i > 1) {
                sb.append('*').append(j - i);
            }
            i = j;
        }
        return sb.toString();
    }

    /** Számformázás: egészek tizedesjegy nélkül, egyébként legfeljebb 6 tizedesjegy. */
    public static String format(double v) {
        if (v == Math.rint(v) && Math.abs(v) < 1e15) {
            return Long.toString((long) v);
        }
        String s = String.format(Locale.ROOT, "%.6f", v);
        s = s.replaceAll("0+$", "");
        return s.endsWith(".") ? s.substring(0, s.length() - 1) : s;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof Instance other && Arrays.equals(p, other.p);
    }

    @Override
    public int hashCode() {
        return Arrays.hashCode(p);
    }
}
