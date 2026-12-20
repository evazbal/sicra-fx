package mx.sicra.core.personal;

import java.text.NumberFormat;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Cambiar el salario de varias personas de una actividad (Eventos → «Cambiar salario»): cuál preseleccionar, si
 * cambia algo y el resumen para confirmar.
 */
public final class CambioSalario {

    /** El salario que hoy tiene una persona en la actividad. */
    public record Actual(int idInsumo, double precio) {
    }

    private CambioSalario() {
    }

    /** El tipo de salario que comparten TODAS, o vacío si no hay o difieren. */
    public static Optional<Integer> comun(List<Actual> actuales) {
        if (actuales.isEmpty()) {
            return Optional.empty();
        }
        int id = actuales.get(0).idInsumo();
        return actuales.stream().allMatch(a -> a.idInsumo() == id) && id > 0 ? Optional.of(id) : Optional.empty();
    }

    /** ¿Todas tienen ya ese tipo de salario con esa misma tarifa? (no hay nada que cambiar). */
    public static boolean sinCambio(List<Actual> actuales, Salario nuevo) {
        return !actuales.isEmpty() && actuales.stream()
                .allMatch(a -> a.idInsumo() == nuevo.idInsumo() && Math.abs(a.precio() - nuevo.precio()) < 0.005);
    }

    /**
     * «Cambiar a 3 personas de JORNAL · $250.00 a JORNADA 5 HORAS · $260.00.»; si tenían salarios distintos,
     * «de varios salarios».
     *
     * @param catalogo para el nombre del salario actual
     */
    public static String resumen(List<Actual> actuales, List<Salario> catalogo, Salario nuevo) {
        int n = actuales.size();
        String quien = n == 1 ? "a 1 persona" : "a " + n + " personas";
        String de;
        boolean mismaTarifa = !actuales.isEmpty()
                && actuales.stream().allMatch(a -> Math.abs(a.precio() - actuales.get(0).precio()) < 0.005);
        Optional<Integer> comun = comun(actuales);
        if (comun.isPresent() && mismaTarifa) {
            String nombre = catalogo.stream().filter(s -> s.idInsumo() == comun.get()).map(Salario::nombre)
                    .findFirst().orElse("salario " + comun.get());
            de = " de " + nombre + " · " + moneda(actuales.get(0).precio());
        } else if (actuales.isEmpty() || actuales.stream().allMatch(a -> a.idInsumo() <= 0)) {
            de = "";
        } else {
            de = " de varios salarios";
        }
        return "Cambiar " + quien + de + " a " + nuevo.texto() + ".";
    }

    private static String moneda(double v) {
        NumberFormat f = NumberFormat.getCurrencyInstance(Locale.forLanguageTag("es-MX"));
        f.setMinimumFractionDigits(2);
        f.setMaximumFractionDigits(2);
        return f.format(v);
    }
}
