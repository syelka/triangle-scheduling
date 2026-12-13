package hu.trianglesched.lowerbound;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A dolgozatban használt tömör alapsorozatok. Az A, B, C bázisok Balogh et al. (2024) inputjai; a
 * D–H bázisokat a {@link CompactBaseSearch} szimulált hűtése találta (a keresés véletlen, ezért egy
 * újabb futás más bázisokat adhat – a dolgozat eredményei ezért ezekre a rögzített sorozatokra
 * hivatkoznak).
 */
public final class KnownBases {

    private KnownBases() {
    }

    /** C, amelyben a 4. helyen álló 5 helyett 11 áll. */
    public static CompactBase d() {
        return CompactBase.parse("D", "96,3,5,3,11,3,5,3,24,3,5,3,5,3,5,3,36,3,5,3,5,3,5,3,24,3,5,3,5,3,5,3");
    }

    /** C, amelyben a 36 helyett 39, a 20. helyen pedig 5 helyett 8 áll. */
    public static CompactBase e() {
        return CompactBase.parse("E", "96,3,5,3,5,3,5,3,24,3,5,3,5,3,5,3,39,3,5,3,8,3,5,3,24,3,5,3,5,3,5,3");
    }

    /** 32 elemű bázis nagy munkák nélkül: 3, 5, 3, 8 ismétlődő mintázat. */
    public static CompactBase f() {
        return CompactBase.parse("F", "96,3,5,3,8,3,5,3,8,3,5,3,8,3,5,3,8,3,5,3,8,3,5,3,5,3,5,3,8,3,5,3");
    }

    /** 48 elemű bázis. */
    public static CompactBase g() {
        return CompactBase.parse("G", "144,3,5,3,5,3,5,3,5,3,5,3,8,3,5,3,8,3,5,3,5,3,5,3,5,3,5,3,14,3,5,3,5,3,20,3,5,3,"
                + "5,3,5,3,5,3,11,3,5,3");
    }

    /** 64 elemű bázis. */
    public static CompactBase h() {
        return CompactBase.parse("H", "192,3,5,3,5,3,8,3,5,3,5,3,5,3,5,3,5,3,5,3,11,3,5,3,14,3,5,3,5,3,5,3,5,3,5,3,5,3,"
                + "5,3,5,3,8,3,5,3,17,3,5,3,5,3,5,3,5,3,5,3,14,3,5,3,5,3");
    }

    /** Az összes bázis névvel (A–H). */
    public static Map<String, CompactBase> all() {
        Map<String, CompactBase> m = new LinkedHashMap<>();
        for (CompactBase b : List.of(CompactBase.a(), CompactBase.b(), CompactBase.c(), d(), e(), f(), g(), h())) {
            m.put(b.name(), b);
        }
        return m;
    }

    /** Egy szó (pl. "AEEDD") multihalmaza: a betűk balról jobbra ágyazódnak egymásba. */
    public static SizeMultiset wordMultiset(String word) {
        Map<String, CompactBase> all = all();
        SizeMultiset s = null;
        for (char c : word.toCharArray()) {
            CompactBase b = base(all, c);
            s = s == null ? b.multiset() : s.nest(b.multiset());
        }
        return s;
    }

    /** Egy szó explicit időrendi sorozata (legfeljebb 60 millió elem). */
    public static long[] wordSequence(String word) {
        Map<String, CompactBase> all = all();
        long[] s = null;
        for (char c : word.toCharArray()) {
            CompactBase b = base(all, c);
            s = s == null ? b.timeSequence() : CompactBase.nest(s, b.timeSequence());
        }
        return s;
    }

    private static CompactBase base(Map<String, CompactBase> all, char c) {
        CompactBase b = all.get(String.valueOf(c));
        if (b == null) {
            throw new IllegalArgumentException("Ismeretlen bázis: " + c + " (A–H)");
        }
        return b;
    }
}
