package mx.sicra.core.personal;

import java.text.NumberFormat;
import java.util.Locale;

/**
 * Tipo de salario: un insumo de categoría MANO DE OBRA con su ÚLTIMO precio ({@code precioinsumos}).
 *
 * @param idInsumo lo que las pantallas guardan como "tipo de salario"
 * @param idPrecio lo que guardan como "costo del salario"
 */
public record Salario(int idInsumo, String nombre, int idPrecio, double precio) {

    /** «JORNADA 5 HORAS (HUEYAPAN) · $260.00». */
    public String texto() {
        NumberFormat f = NumberFormat.getCurrencyInstance(Locale.forLanguageTag("es-MX"));
        f.setMinimumFractionDigits(2);
        f.setMaximumFractionDigits(2);
        return nombre + " · " + f.format(precio);
    }

    @Override
    public String toString() {
        return texto();
    }
}
