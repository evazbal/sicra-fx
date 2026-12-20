package mx.sicra.core.insumos.catalogo;

/** Insumo que puede ser componente de una mezcla: activo y que no es mezcla. */
public record CandidatoComponente(int id, String nombre, int idUnidad, String unidadClave) {

    @Override
    public String toString() {
        return nombre;
    }
}
