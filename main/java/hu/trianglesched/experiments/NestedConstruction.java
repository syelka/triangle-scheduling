package hu.trianglesched.experiments;

import hu.trianglesched.model.Instance;
import hu.trianglesched.model.Schedule;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Szélsőségesen rossz inputok előállítása egymásba ágyazással, Balogh et al. (2024) 5. fejezetének
 * rekurzív lépését általánosítva.
 *
 * <h2>Alapsorozatok</h2>
 * Egy T sorozatot <em>tömörnek</em> nevezünk, ha van olyan ütemezése, amelyben a legnagyobb munka a
 * 0 időpontban kezdődik, minden rés pontosan min(T) hosszú, és a makespan max(T) = |T| · min(T).
 * Ilyenkor az ütemezés optimális, mert eléri az n · p_min triviális alsó korlátot. Az irodalom három
 * rossz példája tömör:
 * <ul>
 *   <li>A = 8, 3, 2, 2 (4 elem; időrendben 8, 2, 3, 2),</li>
 *   <li>B = 48, 18, 12, 12, 5×4, 3×8 (16 elem),</li>
 *   <li>C = 96, 36, 24, 24, 5×12, 3×16 (32 elem; a cikk alapsorozata).</li>
 * </ul>
 *
 * <h2>Beágyazás</h2>
 * Ha X és Y tömör, akkor X-et max(Y)/min(X)-szeresére skálázva X minden rése max(Y) hosszú lesz, és
 * mindegyikbe elhelyezhető Y egy példánya a legnagyobb eleme nélkül (annak szerepét az X-beli munka
 * veszi át). Az így kapott X∘Y sorozat |X| · |Y| elemű és szintén tömör, tehát az optimuma pontosan
 * ismert: OPT = |X| · |Y| · min(Y). A cikk konstrukciója a C∘C (1024 elem) és a (C∘C)∘(C∘C) eset.
 *
 * <p>A Greedy ezeken az inputokon rosszul teljesít, miközben az optimumot semmilyen megoldóval nem
 * kell kiszámítani; ezért alkalmasak hosszú, „nagyon rossz" tesztinputnak.
 */
public final class NestedConstruction {

    /** A három tömör alapsorozat, az optimális ütemezés időrendjében megadva. */
    public enum Base {
        A(new double[]{8, 2, 3, 2}),
        B(new double[]{48, 3, 5, 3, 12, 3, 5, 3, 18, 3, 5, 3, 12, 3, 5, 3}),
        C(new double[]{
                96, 3, 5, 3, 5, 3, 5, 3,
                24, 3, 5, 3, 5, 3, 5, 3,
                36, 3, 5, 3, 5, 3, 5, 3,
                24, 3, 5, 3, 5, 3, 5, 3});

        private final double[] timeSequence;

        Base(double[] timeSequence) {
            this.timeSequence = timeSequence;
        }

        public double[] timeSequence() {
            return timeSequence.clone();
        }

        public int size() {
            return timeSequence.length;
        }
    }

    /**
     * Egy beágyazott sorozat.
     *
     * @param label        a beágyazás leírása kívülről befelé, pl. "CC" = C∘C, "ABC" = (A∘B)∘C
     * @param timeSequence a méretek az optimális ütemezés időrendjében
     */
    public record Nested(String label, double[] timeSequence) {

        public int n() {
            return timeSequence.length;
        }

        /** A beágyazási mélység (az alapsorozatok száma). */
        public int depth() {
            return label.length();
        }

        public Instance instance() {
            return new Instance(timeSequence);
        }

        /** Az optimum: n · p_min (az explicit ütemezés ezt el is éri). */
        public double optimum() {
            double min = Double.POSITIVE_INFINITY;
            for (double v : timeSequence) {
                min = Math.min(min, v);
            }
            return timeSequence.length * min;
        }

        /**
         * Az optimális ütemezés munkasorrendje az {@link #instance()} indexeivel. Sorrendtartó
         * perturbáció (pl. {@link Instance#perturbed}) után is alkalmazható.
         */
        public int[] optimalOrder() {
            Instance inst = instance();
            Map<Double, Integer> next = new HashMap<>();
            for (int j = inst.n() - 1; j >= 0; j--) {
                next.put(inst.p(j), j); // az adott méretű munkák közül a legkisebb index
            }
            int[] order = new int[timeSequence.length];
            for (int t = 0; t < timeSequence.length; t++) {
                int j = next.get(timeSequence[t]);
                order[t] = j;
                next.put(timeSequence[t], j + 1);
            }
            return order;
        }

        /** Az optimális sorrendhez tartozó legkorábbi kezdésű ütemezés az adott (esetleg perturbált) inputon. */
        public Schedule optimalSchedule(Instance inst) {
            return Schedule.earliestStarts(inst, optimalOrder());
        }
    }

    private NestedConstruction() {
    }

    /** Sorozat előállítása a címkéjéből, pl. {@code of("CC")} a cikk 1024 elemű sorozata. */
    public static Nested of(String label) {
        if (label.isEmpty()) {
            throw new IllegalArgumentException("Üres címke.");
        }
        double[] seq = Base.valueOf(label.substring(0, 1)).timeSequence();
        for (int i = 1; i < label.length(); i++) {
            seq = compose(seq, Base.valueOf(label.substring(i, i + 1)).timeSequence());
        }
        return new Nested(label, seq);
    }

    /**
     * Beágyazás: a külső sorozat minden e eleme helyére e · max(inner)/min(outer), majd a belső
     * sorozat az első (legnagyobb) eleme nélkül kerül.
     */
    public static double[] compose(double[] outer, double[] inner) {
        long total = (long) outer.length * inner.length;
        if (total > 50_000_000L) {
            throw new IllegalArgumentException("Túl nagy sorozat: " + total + " elem.");
        }
        double factor = max(inner) / min(outer);
        double[] out = new double[(int) total];
        int idx = 0;
        for (double e : outer) {
            out[idx++] = e * factor;
            System.arraycopy(inner, 1, out, idx, inner.length - 1);
            idx += inner.length - 1;
        }
        return out;
    }

    /** Az összes beágyazott sorozat (az alapsorozatokkal együtt), amelynek elemszáma legfeljebb maxN. */
    public static List<Nested> allUpTo(int maxN) {
        List<Nested> result = new ArrayList<>();
        List<String> level = new ArrayList<>();
        for (Base b : Base.values()) {
            if (b.size() <= maxN) {
                level.add(b.name());
            }
        }
        while (!level.isEmpty()) {
            List<String> nextLevel = new ArrayList<>();
            for (String label : level) {
                Nested nested = of(label);
                result.add(nested);
                for (Base b : Base.values()) {
                    if ((long) nested.n() * b.size() <= maxN) {
                        nextLevel.add(label + b.name());
                    }
                }
            }
            level = nextLevel;
        }
        return result;
    }

    private static double max(double[] s) {
        double m = Double.NEGATIVE_INFINITY;
        for (double v : s) {
            m = Math.max(m, v);
        }
        return m;
    }

    private static double min(double[] s) {
        double m = Double.POSITIVE_INFINITY;
        for (double v : s) {
            m = Math.min(m, v);
        }
        return m;
    }
}
