package hu.trianglesched.greedy;

import hu.trianglesched.model.Schedule;

import java.util.List;

/**
 * A Greedy futásának eredménye.
 *
 * @param schedule  a kapott ütemezés (kezdési idők)
 * @param makespan  a makespan a választott {@link LastGapMode} szerint; {@code ACTUAL} módban ez
 *                  megegyezik {@code schedule.makespan()}-nel, {@code SUM_OF_GAPS} módban a rések
 *                  összege (ami &gt;= {@code schedule.makespan()})
 * @param trace     lépésenkénti napló (csak ha kérték, egyébként üres lista)
 */
public record GreedyResult(Schedule schedule, double makespan, List<Step> trace) {

    /**
     * Egy beszúrási lépés.
     *
     * @param job           a beszúrt munka indexe (méret szerint csökkenő sorrendben)
     * @param size          a munka mérete
     * @param gapPosition   a választott rés helye időrendben (0 = a legelső munka utáni rés)
     * @param gapLength     a választott rés hossza
     * @param lastGap       igaz, ha az utolsó rést választotta
     * @param increase      a makespan növekedése ebben a lépésben
     * @param makespanAfter a makespan a lépés után
     */
    public record Step(int job, double size, int gapPosition, double gapLength, boolean lastGap,
                       double increase, double makespanAfter) {
    }
}
