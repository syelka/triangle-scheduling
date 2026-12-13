package hu.trianglesched.cplex;

import hu.trianglesched.model.Instance;

/**
 * A {@link WorstCaseModel} futásának eredménye.
 *
 * @param n              a munkák száma
 * @param bound          az optimum becslésének módja
 * @param status         a futás kimenetele
 * @param ratio          a talált legrosszabb arány (GR / OPT, ill. GR / L_max)
 * @param ratioUpperBound a CPLEX által bizonyított felső korlát az arányra ezen az n-en (OPTIMAL
 *                       státusznál megegyezik {@code ratio}-val)
 * @param instance       a talált input (valós méretekkel; lásd {@link Instance#integerized})
 * @param chosenGap      chosenGap[i] (i = 1..n-2): melyik résindexet vágta ketté a modellbeli
 *                       Greedy a P_{i+1} érkezésekor (a cikk G_ij indexelése szerint)
 * @param seconds        futási idő másodpercben
 */
public record WorstCaseResult(int n, WorstCaseModel.Bound bound, SolveStatus status, double ratio,
                              double ratioUpperBound, Instance instance, int[] chosenGap,
                              double seconds) {
}
