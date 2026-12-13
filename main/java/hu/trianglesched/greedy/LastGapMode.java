package hu.trianglesched.greedy;

/**
 * Az utolsó rés (a legkésőbbi kezdési időtől a makespanig tartó szakasz) értelmezése.
 *
 * <p>A két cikk itt finoman eltér. Dürr et al. (2018) 1. definíciója szerint a makespan
 * max_j (s_j + p_j), és az utolsó rés ennek és az utolsó kezdési időnek a különbsége
 * ({@link #ACTUAL}). Ha egy középső résbe szúrt munka miatt a későbbi munkákat eltoljuk, a
 * makespan nem feltétlenül nő az eltolás mértékével, mert egy korábbi, hosszú munka vége
 * is lehet a maximum.
 *
 * <p>Balogh et al. (2024) kvadratikus modellje (2. egyenlet) a makespant a rések összegeként
 * számolja, és az utolsó rés hosszát az eltolás után is változatlannak tekinti
 * ({@link #SUM_OF_GAPS}). Ebben a modellben a végeredmény nem függ a döntetlen-kezeléstől
 * (az egyenlő rések felcserélhetők), és mindig felülről becsüli az ütemezés valódi makespanjét.
 */
public enum LastGapMode {
    /** Valódi makespan: max_j (s_j + p_j); az utolsó rés = makespan - utolsó kezdési idő. */
    ACTUAL,
    /** A makespan a rések összege; az utolsó rés az utolsó munkával együtt tolódik. */
    SUM_OF_GAPS
}
