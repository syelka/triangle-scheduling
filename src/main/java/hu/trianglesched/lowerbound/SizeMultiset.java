package hu.trianglesched.lowerbound;

import java.math.BigInteger;
import java.util.Collections;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;

/**
 * Egész méretek multihalmaza tömörített alakban: méret → darabszám. A darabszámok és a méretek
 * {@link BigInteger} típusúak, így a több billió elemű beágyazott sorozatok is pontosan ábrázolhatók
 * (egy C∘C∘…∘C sorozat k szintje 32^k munkát jelent, de csak legfeljebb 7k különböző méretet).
 */
public final class SizeMultiset {

    private final NavigableMap<BigInteger, BigInteger> counts; // csökkenő sorrend

    private SizeMultiset(NavigableMap<BigInteger, BigInteger> counts) {
        this.counts = counts;
    }

    /** Multihalmaz egy méretsorozatból (a sorrend nem számít). */
    public static SizeMultiset of(long... sizes) {
        NavigableMap<BigInteger, BigInteger> m = new TreeMap<>(Collections.reverseOrder());
        for (long s : sizes) {
            if (s <= 0) {
                throw new IllegalArgumentException("A méreteknek pozitívnak kell lenniük: " + s);
            }
            m.merge(BigInteger.valueOf(s), BigInteger.ONE, BigInteger::add);
        }
        return new SizeMultiset(m);
    }

    /** A méretek csökkenő sorrendben, darabszámmal. */
    public NavigableMap<BigInteger, BigInteger> entries() {
        return Collections.unmodifiableNavigableMap(counts);
    }

    /** Az elemek száma (n). */
    public BigInteger size() {
        BigInteger n = BigInteger.ZERO;
        for (BigInteger c : counts.values()) {
            n = n.add(c);
        }
        return n;
    }

    public BigInteger max() {
        return counts.firstKey();
    }

    public BigInteger min() {
        return counts.lastKey();
    }

    public int distinct() {
        return counts.size();
    }

    /** Minden méret szorzása egy pozitív egésszel. */
    public SizeMultiset times(BigInteger factor) {
        NavigableMap<BigInteger, BigInteger> m = new TreeMap<>(Collections.reverseOrder());
        for (Map.Entry<BigInteger, BigInteger> e : counts.entrySet()) {
            m.put(e.getKey().multiply(factor), e.getValue());
        }
        return new SizeMultiset(m);
    }

    /**
     * A beágyazás (X∘Y) multihalmaza: X minden méretét max(Y)/min(X)-szeresére, Y-t pedig egyben
     * hagyva – az egészértékűség miatt mindkettőt a közös többszörösre skálázva –, és X minden
     * eleméhez Y egy példányát a legnagyobb eleme nélkül véve. Az eredmény |X| · |Y| elemű.
     */
    public SizeMultiset nest(SizeMultiset inner) {
        BigInteger g = inner.max().gcd(this.min());
        BigInteger outerFactor = inner.max().divide(g);  // X · max(Y)/g
        BigInteger innerFactor = this.min().divide(g);   // Y · min(X)/g
        NavigableMap<BigInteger, BigInteger> m = new TreeMap<>(Collections.reverseOrder());
        for (Map.Entry<BigInteger, BigInteger> e : counts.entrySet()) {
            m.merge(e.getKey().multiply(outerFactor), e.getValue(), BigInteger::add);
        }
        BigInteger copies = this.size();
        boolean skippedMax = false;
        for (Map.Entry<BigInteger, BigInteger> e : inner.counts.entrySet()) {
            BigInteger c = e.getValue();
            if (!skippedMax) {           // a belső sorozat legnagyobb eleme kimarad
                c = c.subtract(BigInteger.ONE);
                skippedMax = true;
            }
            if (c.signum() > 0) {
                m.merge(e.getKey().multiply(innerFactor), c.multiply(copies), BigInteger::add);
            }
        }
        return new SizeMultiset(m);
    }

    @Override
    public String toString() {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<BigInteger, BigInteger> e : counts.entrySet()) {
            if (sb.length() > 0) {
                sb.append(", ");
            }
            sb.append(e.getKey());
            if (!e.getValue().equals(BigInteger.ONE)) {
                sb.append('*').append(e.getValue());
            }
        }
        return sb.toString();
    }
}
