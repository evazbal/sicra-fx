package mx.sicra.core.aplicaciones;

import java.time.LocalDate;

/**
 * Una aplicación del programa de nutrición, como la ofrece el selector.
 *
 * @param etapa       etapa objetivo como se guarda (p. ej. VEGETATIVO_TEMPRANO), o ''
 * @param insumos     cuántos insumos lleva
 * @param sinPrecio   cuántos de sus insumos no tienen precio (no suman al costo)
 * @param costo       Σ dosis × último precio de cada insumo
 */
public record AplicacionElegible(int id, String descripcion, LocalDate fecha, String etapa, int insumos,
        int sinPrecio, double costo) {

    /** La etapa para mostrar: «Vegetativo temprano». */
    public String etapaTexto() {
        if (etapa == null || etapa.isBlank()) {
            return "";
        }
        String t = etapa.trim().replace('_', ' ').toLowerCase(java.util.Locale.ROOT);
        return Character.toUpperCase(t.charAt(0)) + t.substring(1);
    }
}
