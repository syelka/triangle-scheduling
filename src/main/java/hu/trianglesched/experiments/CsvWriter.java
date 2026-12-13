package hu.trianglesched.experiments;

import java.io.Closeable;
import java.io.IOException;
import java.io.PrintWriter;
import java.math.BigDecimal;
import java.math.MathContext;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Egyszerű CSV-író (vessző elválasztó, pont tizedesjel, UTF-8), soronként azonnal ír, így egy
 * hosszú, megszakított kísérlet eddigi eredményei is megmaradnak.
 */
public final class CsvWriter implements Closeable {

    private final PrintWriter out;

    public CsvWriter(Path path, List<String> header) throws IOException {
        Path parent = path.toAbsolutePath().getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        this.out = new PrintWriter(Files.newBufferedWriter(path, StandardCharsets.UTF_8));
        write(List.copyOf(header));
    }

    public void write(List<?> values) {
        out.println(values.stream().map(CsvWriter::cell).collect(Collectors.joining(",")));
        out.flush();
    }

    private static String cell(Object v) {
        String s;
        if (v instanceof Double d) {
            if (Double.isNaN(d) || Double.isInfinite(d)) {
                s = "";
            } else if (d == Math.rint(d) && Math.abs(d) < 1e15) {
                s = Long.toString(d.longValue());
            } else {
                s = new BigDecimal(d).round(new MathContext(10)).stripTrailingZeros().toPlainString();
            }
        } else {
            s = String.valueOf(v);
        }
        if (s.contains(",") || s.contains("\"") || s.contains("\n")) {
            s = "\"" + s.replace("\"", "\"\"") + "\"";
        }
        return s;
    }

    @Override
    public void close() {
        out.close();
    }
}
