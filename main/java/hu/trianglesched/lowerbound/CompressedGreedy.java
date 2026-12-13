package hu.trianglesched.lowerbound;

import java.math.BigInteger;
import java.util.Collections;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;

/**
 * A Greedy résösszeg szerinti makespanje ({@link hu.trianglesched.greedy.LastGapMode#SUM_OF_GAPS})
 * tömörített multihalmazon.
 *
 * <p>A résösszeg-modellben az eredmény csak a rések hosszának multihalmazától függ: minden lépés a
 * legnagyobb, x hosszú rést egy p és egy max(x - p, p) hosszú résre cseréli, és a makespan
 * max(0, 2p - x)-szel nő. Ha c darab azonos p méretű munka érkezik, és a legnagyobb rés m példányban
 * van meg, akkor az első min(c, m) munka mind egy-egy ilyen résbe kerül, mert a keletkező új rések
 * egyike sem hosszabb x-nél. A munkákat így méretcsoportonként, a réseket pedig hossz szerint
 * csoportosítva dolgozhatjuk fel; a lépésszám a különböző méretek és réshosszak számától függ, nem
 * a munkák számától. Ezzel a 32^10 ≈ 10^15 elemű beágyazott sorozatok is ezredmásodpercek alatt
 * kiértékelhetők.
 *
 * <p>Az eredmény bitre megegyezik a {@link hu.trianglesched.greedy.GreedyScheduler} résösszeg szerinti
 * értékével (ezt tesztek ellenőrzik), amely Balogh et al. (2024) szerint a méretek kis
 * megváltoztatásával a definíció szerinti Greedyvel is elérhető.
 */
public final class CompressedGreedy {

    private CompressedGreedy() {
    }

    /** A résösszeg szerinti makespan. */
    public static BigInteger gapSumMakespan(SizeMultiset jobs) {
        NavigableMap<BigInteger, BigInteger> gaps = new TreeMap<>(Collections.reverseOrder());
        BigInteger total = BigInteger.ZERO;
        boolean first = true;
        for (Map.Entry<BigInteger, BigInteger> group : jobs.entries().entrySet()) {
            BigInteger p = group.getKey();
            BigInteger c = group.getValue();
            if (first) { // az első munka egyetlen p_1 hosszú rést hoz létre
                gaps.put(p, BigInteger.ONE);
                total = p;
                c = c.subtract(BigInteger.ONE);
                first = false;
            }
            BigInteger twoP = p.shiftLeft(1);
            while (c.signum() > 0) {
                Map.Entry<BigInteger, BigInteger> top = gaps.firstEntry();
                BigInteger x = top.getKey();
                BigInteger k = c.min(top.getValue());
                BigInteger left = top.getValue().subtract(k);
                if (left.signum() == 0) {
                    gaps.remove(x);
                } else {
                    gaps.put(x, left);
                }
                gaps.merge(p, k, BigInteger::add);
                gaps.merge(x.subtract(p).max(p), k, BigInteger::add);
                if (twoP.compareTo(x) > 0) {
                    total = total.add(twoP.subtract(x).multiply(k));
                }
                c = c.subtract(k);
            }
        }
        return total;
    }

    /** A hányados double pontossággal. */
    public static double ratio(BigInteger numerator, BigInteger denominator) {
        return new java.math.BigDecimal(numerator).divide(new java.math.BigDecimal(denominator),
                java.math.MathContext.DECIMAL64).doubleValue();
    }
}
