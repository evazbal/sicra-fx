package mx.sicra.core.nutricion;

/**
 * Un insumo dentro de una aplicación: categoría (solo NUTRIENTE cuenta para el SAT), dosis (kg o L por la
 * aplicación), costo unitario y su contenido como fracciones ({@link Elementos#fracciones}).
 */
public record InsumoAplicado(String categoria, double dosis, double costo, Elementos contenido) {

    public InsumoAplicado {
        contenido = contenido == null ? Elementos.CERO : contenido;
    }

    public boolean esNutriente() {
        return "NUTRIENTE".equals(categoria);
    }
}
