package hu.trianglesched.greedy;

/**
 * Döntetlen-kezelés, ha több maximális hosszúságú rés is van.
 *
 * <ul>
 *   <li>{@link #FIRST}: az időben első maximális rés (Dürr et al. 2018, 3. definíció szerinti
 *       eredeti szabály).</li>
 *   <li>{@link #LAST}: az időben utolsó maximális rés. Balogh et al. (2024) a modelljükben
 *       bármelyik maximális rést megengedik, és pl. a 8,3,2,2 inputnál épp az utolsó rés
 *       választása adja a 9-es makespant.</li>
 * </ul>
 */
public enum TieBreak {
    FIRST,
    LAST
}
