package hu.trianglesched.cplex;

import ilog.cplex.IloCplex;

/**
 * Segédfüggvények a CPLEX elérhetőségének ellenőrzéséhez. A cplex.jar a fordításhoz kell, a
 * futtatáshoz pedig a natív könyvtár is (pl. Windows: cplex2212.dll, Linux: libcplex2212.so),
 * amelyet a {@code -Djava.library.path=...} JVM-kapcsolóval kell megadni.
 */
public final class CplexSupport {

    private static Boolean available;
    private static String problem;

    private CplexSupport() {
    }

    /** Igaz, ha egy {@link IloCplex} példány létrehozható (megvan a jar és a natív könyvtár). */
    public static synchronized boolean isAvailable() {
        if (available == null) {
            try {
                IloCplex cplex = new IloCplex();
                cplex.end();
                available = true;
            } catch (Throwable t) { // UnsatisfiedLinkError, NoClassDefFoundError, IloException
                available = false;
                problem = t.getClass().getSimpleName() + ": " + t.getMessage();
            }
        }
        return available;
    }

    /** Ha a CPLEX nem érhető el, a hiba leírása és teendők; egyébként null. */
    public static String problemDescription() {
        if (isAvailable()) {
            return null;
        }
        return "A CPLEX nem érhető el (" + problem + ").\n"
                + "Teendők:\n"
                + "  1. Telepítsd a cplex.jar-t a helyi Maven repóba (lásd README).\n"
                + "  2. Add meg a natív könyvtár helyét: -Djava.library.path=<CPLEX_STUDIO>/cplex/bin/<platform>\n"
                + "     (Windows: x64_win64, Linux: x86-64_linux, macOS: arm64_osx vagy x86-64_osx).";
    }
}
