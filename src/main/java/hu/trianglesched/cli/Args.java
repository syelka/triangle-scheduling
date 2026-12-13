package hu.trianglesched.cli;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** Minimális parancssori argumentum-feldolgozó: {@code --kulcs érték} és {@code --kapcsoló}. */
final class Args {

    private final Map<String, String> values = new HashMap<>();
    private final Set<String> flags = new HashSet<>();
    private final Set<String> used = new HashSet<>();

    Args(String[] args, int from, Set<String> flagNames) {
        for (int i = from; i < args.length; i++) {
            String a = args[i];
            if (!a.startsWith("--")) {
                throw new IllegalArgumentException("Váratlan argumentum: " + a);
            }
            String key = a.substring(2);
            int eq = key.indexOf('=');
            if (eq >= 0) {
                values.put(key.substring(0, eq), key.substring(eq + 1));
            } else if (flagNames.contains(key)) {
                flags.add(key);
            } else if (i + 1 < args.length) {
                values.put(key, args[++i]);
            } else {
                throw new IllegalArgumentException("Hiányzó érték: --" + key);
            }
        }
    }

    boolean has(String key) {
        used.add(key);
        return values.containsKey(key);
    }

    boolean flag(String key) {
        used.add(key);
        return flags.contains(key);
    }

    String get(String key, String def) {
        used.add(key);
        return values.getOrDefault(key, def);
    }

    String require(String key) {
        used.add(key);
        String v = values.get(key);
        if (v == null) {
            throw new IllegalArgumentException("Kötelező opció: --" + key);
        }
        return v;
    }

    int getInt(String key, int def) {
        return Integer.parseInt(get(key, Integer.toString(def)));
    }

    long getLong(String key, long def) {
        return Long.parseLong(get(key, Long.toString(def)));
    }

    double getDouble(String key, double def) {
        return Double.parseDouble(get(key, Double.toString(def)));
    }

    /** Hibát dob, ha olyan opciót adtak meg, amelyet a parancs nem ismer (elírás elleni védelem). */
    void checkAllUsed() {
        for (String k : values.keySet()) {
            if (!used.contains(k)) {
                throw new IllegalArgumentException("Ismeretlen opció ehhez a parancshoz: --" + k);
            }
        }
        for (String k : flags) {
            if (!used.contains(k)) {
                throw new IllegalArgumentException("Ismeretlen kapcsoló ehhez a parancshoz: --" + k);
            }
        }
    }
}
