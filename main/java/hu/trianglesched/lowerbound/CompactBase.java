package hu.trianglesched.lowerbound;

import hu.trianglesched.model.Instance;
import hu.trianglesched.model.Schedule;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

/**
 * Tömör alapsorozat: egy ütemezés időrendi méretsorozata, amelyben a t. munka a t · g időpontban
 * kezdődik (g a legkisebb méret), az első munka mérete n · g, és az ütemezés megengedett.
 *
 * <p>Egy tömör sorozat optimuma pontosan n · g: az ütemezés ezt a makespant adja, és n · p_min
 * alsó korlát. Két tömör sorozat beágyazása ({@link #nest}) ismét tömör, ezért a beágyazott
 * sorozatok optimuma megoldó nélkül, bizonyítottan ismert.
 *
 * @param name         rövid név (pl. "C")
 * @param timeSequence a méretek az ütemezés időrendjében
 */
public record CompactBase(String name, long[] timeSequence) {

    public CompactBase {
        timeSequence = timeSequence.clone();
        String problem = violation(timeSequence);
        if (problem != null) {
            throw new IllegalArgumentException("A(z) " + name + " sorozat nem tömör: " + problem);
        }
    }

    /** Balogh et al. (2024) 8, 3, 2, 2 inputja (időrendben 8, 2, 3, 2). */
    public static CompactBase a() {
        return new CompactBase("A", new long[]{8, 2, 3, 2});
    }

    /** Balogh et al. (2024) 48, 18, 12, 12, 5×4, 3×8 inputja. */
    public static CompactBase b() {
        return new CompactBase("B", new long[]{48, 3, 5, 3, 12, 3, 5, 3, 18, 3, 5, 3, 12, 3, 5, 3});
    }

    /** Balogh et al. (2024) 32 elemű alapsorozata (96, 36, 24, 24, 5×12, 3×16). */
    public static CompactBase c() {
        return new CompactBase("C", new long[]{
                96, 3, 5, 3, 5, 3, 5, 3, 24, 3, 5, 3, 5, 3, 5, 3,
                36, 3, 5, 3, 5, 3, 5, 3, 24, 3, 5, 3, 5, 3, 5, 3});
    }

    /** Sorozat beolvasása vesszővel elválasztott időrendi méretekből. */
    public static CompactBase parse(String name, String text) {
        return new CompactBase(name, Arrays.stream(text.trim().split("[,;\\s]+")).mapToLong(Long::parseLong).toArray());
    }

    /** Ha a sorozat nem tömör, a hiba leírása; egyébként null. */
    public static String violation(long[] seq) {
        int n = seq.length;
        if (n == 0) {
            return "üres";
        }
        long g = Arrays.stream(seq).min().getAsLong();
        if (g <= 0) {
            return "nem pozitív méret";
        }
        if (seq[0] != n * g) {
            return "az első méret " + seq[0] + ", nem n · min = " + n * g;
        }
        for (int t = 0; t < n; t++) {
            if (t * g + seq[t] > n * g) {
                return "a(z) " + t + ". munka túlnyúlik a makespanen";
            }
            for (int u = t + 1; u < n; u++) {
                if (Math.min(seq[t], seq[u]) > (u - t) * g) {
                    return "a(z) " + t + ". és " + u + ". munka túl közel van egymáshoz";
                }
            }
        }
        return null;
    }

    public int n() {
        return timeSequence.length;
    }

    public long unit() {
        return Arrays.stream(timeSequence).min().getAsLong();
    }

    public SizeMultiset multiset() {
        return SizeMultiset.of(timeSequence);
    }

    @Override
    public long[] timeSequence() {
        return timeSequence.clone();
    }

    /** A méretek vesszővel elválasztva, időrendben. */
    public String sequenceText() {
        StringBuilder sb = new StringBuilder();
        for (long v : timeSequence) {
            if (sb.length() > 0) {
                sb.append(", ");
            }
            sb.append(v);
        }
        return sb.toString();
    }

    // ------------------------------------------------------------------------------------------
    // Explicit beágyazás (ellenőrzéshez; a munkák száma a tényleges hossz)

    /**
     * Időrendi sorozatok beágyazása egész aritmetikával: a külső sorozat minden e eleme helyére
     * e · max(Y)/g, utána a belső sorozat az első eleme nélkül, · min(X)/g szorzóval
     * (g = lnko(max(Y), min(X))).
     */
    public static long[] nest(long[] outer, long[] inner) {
        long maxIn = Arrays.stream(inner).max().getAsLong();
        long minOut = Arrays.stream(outer).min().getAsLong();
        long g = gcd(maxIn, minOut);
        long fo = maxIn / g;
        long fi = minOut / g;
        long total = Math.multiplyExact((long) outer.length, (long) inner.length);
        if (total > 60_000_000L) {
            throw new IllegalArgumentException("Túl hosszú sorozat: " + total + " elem.");
        }
        long[] out = new long[(int) total];
        int idx = 0;
        for (long e : outer) {
            out[idx++] = Math.multiplyExact(e, fo);
            for (int i = 1; i < inner.length; i++) {
                out[idx++] = Math.multiplyExact(inner[i], fi);
            }
        }
        return out;
    }

    /** A bázis k-szoros beágyazása (X∘X∘…∘X) explicit időrendi sorozatként. */
    public long[] power(int k) {
        long[] s = timeSequence.clone();
        for (int i = 1; i < k; i++) {
            s = nest(s, timeSequence);
        }
        return s;
    }

    /** Az időrendi sorozat inputként (a méretek csökkenő sorrendbe rendezve). */
    public static Instance instance(long[] seq) {
        return new Instance(Arrays.stream(seq).asDoubleStream().toArray());
    }

    /**
     * A tömör ütemezés munkasorrendje az {@link Instance} indexeivel; sorrendtartó perturbáció után
     * is alkalmazható.
     */
    public static int[] plantedOrder(long[] seq) {
        Instance inst = instance(seq);
        Map<Double, Integer> next = new HashMap<>();
        for (int j = inst.n() - 1; j >= 0; j--) {
            next.put(inst.p(j), j);
        }
        int[] order = new int[seq.length];
        for (int t = 0; t < seq.length; t++) {
            int j = next.get((double) seq[t]);
            order[t] = j;
            next.put((double) seq[t], j + 1);
        }
        return order;
    }

    /** A tömör ütemezés (legkorábbi kezdéssel) az adott, esetleg perturbált inputon. */
    public static Schedule plantedSchedule(Instance inst, long[] seq) {
        return Schedule.earliestStarts(inst, plantedOrder(seq));
    }

    private static long gcd(long a, long b) {
        while (b != 0) {
            long t = a % b;
            a = b;
            b = t;
        }
        return a;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof CompactBase c && c.name.equals(name) && Arrays.equals(c.timeSequence, timeSequence);
    }

    @Override
    public int hashCode() {
        return 31 * name.hashCode() + Arrays.hashCode(timeSequence);
    }

    @Override
    public String toString() {
        return name + " = (" + sequenceText() + ")";
    }
}
