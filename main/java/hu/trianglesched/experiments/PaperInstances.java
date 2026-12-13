package hu.trianglesched.experiments;

import hu.trianglesched.model.Instance;

import java.util.List;

/**
 * A két cikkben közölt konkrét inputok a publikált értékekkel, a reprodukáláshoz.
 *
 * <p>A Balogh et al. (2024) 1–3. táblázatában szereplő Greedy-értékek a modell szerinti
 * (tetszőleges döntetlen-kezelésű, résösszeg-alapú) értékek; a valódi algoritmusban ezek az
 * epsilon-perturbációval érhetők el (lásd {@link Instance#perturbed}).
 */
public final class PaperInstances {

    /**
     * @param source         forrás (cikk, táblázat)
     * @param jobs           az input
     * @param publishedGreedy a közölt Greedy makespan (a közölt arány · OPT, ahol csak arány szerepel)
     * @param publishedOpt   a közölt optimum
     * @param note           megjegyzés
     */
    public record Entry(String source, Instance jobs, double publishedGreedy, double publishedOpt, String note) {
    }

    private PaperInstances() {
    }

    public static List<Entry> all() {
        return List.of(
                e("Dürr 2018, 5. ábra", "20,20,10,5,5,4,4,4,4", 42, 40, "1,05-ös alsó korlát"),
                e("Balogh 2024, 1. tábl.", "8,3,2,2", 9, 8, "R = 9/8"),
                e("Balogh 2024, 1. tábl.", "10,3,2,2,2", 11, 10, "R = 11/10"),
                e("Balogh 2024, 1. tábl.", "8,3,2,2,1,1", 9, 8, "R = 9/8"),
                e("Balogh 2024, 1. tábl.", "8,3,2,2,1,1,1", 9, 8, "R = 9/8"),
                e("Balogh 2024, 1. tábl.", "8,8,3,3,2,2,2,2", 18, 16, "R = 9/8"),
                e("Balogh 2024, 1. tábl.", "10,3,2,2,2,1,1,1,1", 11, 10, "R = 11/10"),
                e("Balogh 2024, 1. tábl.", "24,9,6,6,3,2,2,2,2,2", 27, 24, "R = 9/8"),
                e("Balogh 2024, 2. tábl.", "13,13,8,5,5,3,3,3,3", 33, 32,
                        "GR/OPT = 33/32; a táblázat GR/LB = 32/29 értéke elírás, 33/29 ≈ 1,138 a helyes"),
                e("Balogh 2024, 2. tábl.", "40,15,10,10,5,4,4,4,4,4", 47, 44, "GR/LB = 47/40"),
                e("Balogh 2024, 2. tábl.", "88,33,22,22,11,8,8,8,8,8,8", 103, 94, "GR/LB = 103/88"),
                e("Balogh 2024, 2. tábl.", "30,30,12,12,12,6,5,5,5,5,5,5", 69, 66, "GR/LB = 23/20"),
                e("Balogh 2024, 3. tábl.", "16,6,4,4,2,2,2,2,1,1,1,1,1", 18, 16, "R = 9/8"),
                e("Balogh 2024, 3. tábl.", "48,18,12,12,5,4,4,4,4,4,3,3,3,3", 55, 48, "R = 55/48"),
                e("Balogh 2024, 3. tábl.", "48,18,12,12,5,5,4,4,4,3,3,3,3,3,3", 56, 48, "R = 7/6"),
                e("Balogh 2024, 3. tábl.", "48,18,12,12,5,5,5,5,3,3,3,3,3,3,3,3", 56, 48, "R = 7/6"),
                new Entry("Balogh 2024, 5. fej.", RecursiveConstruction.step(0), 114, 96, "32 elemű alapsorozat"),
                new Entry("Balogh 2024, 4. tábl.", RecursiveConstruction.step(1), 3814, 3072, "1024 elem"));
    }

    private static Entry e(String source, String jobs, double gr, double opt, String note) {
        return new Entry(source, Instance.parse(jobs), gr, opt, note);
    }
}
