package mx.sicra.core.insumos.catalogo;

/** Renglón de la lista del catálogo. */
public record InsumoListado(int id, String nombre, String fichaTecnica, String fabricante, String categoria,
        String ingredienteActivoTexto, String estadoFisico, boolean mezcla, boolean activo) {

    public boolean tieneFicha() {
        return fichaTecnica != null && !fichaTecnica.isBlank();
    }
}
