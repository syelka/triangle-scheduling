package hu.trianglesched.lowerbound;

import hu.trianglesched.bounds.LowerBounds;
import hu.trianglesched.experiments.InstanceFamily;
import hu.trianglesched.greedy.GreedyScheduler;
import hu.trianglesched.greedy.LastGapMode;
import hu.trianglesched.greedy.TieBreak;
import hu.trianglesched.model.Instance;
import hu.trianglesched.model.Schedule;
import org.junit.jupiter.api.Test;

import java.math.BigInteger;
import java.util.Arrays;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LowerBoundTest {

    private static final GreedyScheduler GAP_SUM = new GreedyScheduler(TieBreak.FIRST, LastGapMode.SUM_OF_GAPS);

    @Test
    void compressedGreedyEqualsExplicitOnRandomInputs() {
        Random rnd = new Random(9);
        for (int it = 0; it < 2000; it++) {
            Instance in = InstanceFamily.values()[it % 3].generate(rnd, 1 + rnd.nextInt(40), 2 + rnd.nextInt(60));
            long[] sizes = Arrays.stream(in.sizes()).mapToLong(d -> (long) d).toArray();
            BigInteger compressed = CompressedGreedy.gapSumMakespan(SizeMultiset.of(sizes));
            assertEquals(GAP_SUM.run(in).makespan(), compressed.doubleValue(), in.toString());
        }
    }

    @Test
    void compressedGreedyEqualsExplicitOnNestedWords() {
        for (String word : new String[]{"A", "C", "AC", "CA", "CC", "BD", "DE", "FA", "ABC", "AEE"}) {
            long[] seq = KnownBases.wordSequence(word);
            Instance in = CompactBase.instance(seq);
            assertEquals(GAP_SUM.run(in).makespan(), CompressedGreedy.gapSumMakespan(KnownBases.wordMultiset(word)).doubleValue(), word);
            assertEquals(BigInteger.valueOf(seq.length), KnownBases.wordMultiset(word).size(), word);
        }
    }

    @Test
    void nestedWordsAreCompactWithProvenOptimum() {
        for (String word : new String[]{"A", "B", "C", "D", "E", "F", "G", "H", "AC", "CD", "EF", "ACD", "BE"}) {
            long[] seq = KnownBases.wordSequence(word);
            assertEquals(null, CompactBase.violation(seq), word);
            Instance in = CompactBase.instance(seq);
            Schedule s = CompactBase.plantedSchedule(in, seq);
            assertTrue(s.isFeasible(0), word);
            assertEquals(LowerBounds.trivial(in), s.makespan(), word); // optimális
        }
    }

    @Test
    void reproducesPublishedValues() {
        // Balogh et al.: a 32 és az 1024 elemű sorozaton 114/96, ill. 3814/3072
        assertEquals(114.0 / 96.0, LowerBoundStudy.modelRatio(KnownBases.wordMultiset("C")), 1e-12);
        assertEquals(3814.0 / 3072.0, LowerBoundStudy.modelRatio(KnownBases.wordMultiset("CC")), 1e-12);
    }

    @Test
    void perturbedGreedyReachesModelOnCcd() {
        long[] seq = KnownBases.wordSequence("CCD");
        Instance pert = CompactBase.instance(seq).perturbed(1000, 1, 0);
        double g = new GreedyScheduler().run(pert).makespan();
        Schedule planted = CompactBase.plantedSchedule(pert, seq);
        assertTrue(planted.isFeasible(0));
        double model = LowerBoundStudy.modelRatio(KnownBases.wordMultiset("CCD"));
        assertEquals(model, g / planted.makespan(), 1e-4);
    }

    @Test
    void searchKeepsCompactness() {
        CompactBaseSearch.Result r = new CompactBaseSearch(1, 4, 300, 0.0003).search("T", CompactBase.c());
        assertEquals(null, CompactBase.violation(r.base().timeSequence()));
        assertTrue(r.objective() >= CompactBaseSearch.objective(CompactBase.c().timeSequence(), 4) - 1e-12);
    }
}
