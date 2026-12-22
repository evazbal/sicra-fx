package mx.sicra.fx.componentes;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.function.BiPredicate;
import java.util.function.IntPredicate;

/**
 * Lógica pura de la tabla editable (sin pantalla, se prueba con JUnit): a qué celda moverse y cómo pasar
 * números y fechas entre lo que se ve, lo que se edita y lo que se guarda.
 */
final class EdicionTabla {

    private EdicionTabla() {
    }

    static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final List<DateTimeFormatter> FECHAS_ACEPTADAS = List.of(
            DateTimeFormatter.ofPattern("d/M/uuuu"), DateTimeFormatter.ofPattern("d-M-uuuu"),
            DateTimeFormatter.ofPattern("d/M/uu"), DateTimeFormatter.ofPattern("d-M-uu"));

    /**
     * Siguiente celda editable al avanzar (Tab) o retroceder (Mayús+Tab) recorriendo fila por fila, sin dar la
     * vuelta al final ni al principio. {@code null} si no hay más.
     */
    static int[] siguiente(int fila, int columna, int filas, int columnas, BiPredicate<Integer, Integer> editable,
            boolean atras) {
        int total = filas * columnas;
        int paso = atras ? -1 : 1;
        for (int k = fila * columnas + columna + paso; k >= 0 && k < total; k += paso) {
            if (editable.test(k / columnas, k % columnas)) {
                return new int[]{k / columnas, k % columnas};
            }
        }
        return null;
    }

    /** Columna editable siguiente (o anterior) en la misma fila; -1 si no hay. */
    static int enFila(int columna, int columnas, IntPredicate editable, boolean atras) {
        int paso = atras ? -1 : 1;
        for (int c = columna + paso; c >= 0 && c < columnas; c += paso) {
            if (editable.test(c)) {
                return c;
            }
        }
        return -1;
    }

    /** Columna editable más cercana a {@code columna} (primero a la derecha); -1 si la fila no tiene ninguna. */
    static int cercana(int columna, int columnas, IntPredicate editable) {
        if (columna >= 0 && columna < columnas && editable.test(columna)) {
            return columna;
        }
        for (int d = 1; d < columnas; d++) {
            if (columna + d < columnas && editable.test(columna + d)) {
                return columna + d;
            }
            if (columna - d >= 0 && editable.test(columna - d)) {
                return columna - d;
            }
        }
        return -1;
    }

    /** Número tal como se edita: sin separador de miles, a lo más {@code decimales} decimales, sin ceros de sobra. */
    static String textoDecimal(Number n, int decimales) {
        if (n == null) {
            return "";
        }
        double d = n.doubleValue();
        if (Double.isNaN(d) || Double.isInfinite(d)) {
            return "";
        }
        BigDecimal b = BigDecimal.valueOf(d).setScale(decimales, RoundingMode.HALF_UP).stripTrailingZeros();
        return b.signum() == 0 ? "0" : b.toPlainString();
    }

    /** Lo capturado en una celda decimal; vacío = 0. */
    static Double leerDecimal(String texto) {
        BigDecimal b = FormatosFX.leerDecimal(texto == null ? null : texto.trim());
        return b == null ? 0.0 : b.doubleValue();
    }

    /** Lo capturado en una celda decimal opcional; vacío = {@code null}. */
    static Double leerDecimalOpcional(String texto) {
        BigDecimal b = FormatosFX.leerDecimal(texto == null ? null : texto.trim());
        return b == null ? null : b.doubleValue();
    }

    /** Lo capturado en una celda entera; vacío = 0. */
    static Integer leerEntero(String texto) {
        String t = texto == null ? "" : texto.trim();
        if (t.isEmpty()) {
            return 0;
        }
        try {
            return Integer.valueOf(t);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Número demasiado grande.");
        }
    }

    /** Fecha capturada (dd/mm/aaaa, también d/m/aa o con guiones); vacío = sin fecha. */
    static LocalDate leerFecha(String texto) {
        String t = texto == null ? "" : texto.trim();
        if (t.isEmpty()) {
            return null;
        }
        for (DateTimeFormatter f : FECHAS_ACEPTADAS) {
            try {
                LocalDate d = LocalDate.parse(t, f.withResolverStyle(java.time.format.ResolverStyle.STRICT));
                return d.getYear() < 100 ? d.plusYears(2000) : d;
            } catch (DateTimeParseException e) {
                // probar el siguiente formato
            }
        }
        throw new IllegalArgumentException("Fecha no válida: escríbala como dd/mm/aaaa.");
    }

    static String textoFecha(LocalDate d) {
        return d == null ? "" : FECHA.format(d);
    }
}
