package mx.sicra.core.actividades;

/**
 * Una categoría de inversión con sus conteos.
 *
 * @param actividades       actividades que tiene (activas y de baja)
 * @param actividadesActivas las activas
 * @param usos              veces que se usaron sus actividades (eventos, gastos distribuibles, reportes móviles)
 */
public record Categoria(int id, DatosCategoria datos, boolean activo, int actividades, int actividadesActivas, int usos) {

    public String nombre() {
        return datos.nombre();
    }

    public boolean distribuible() {
        return datos.distribuible();
    }

    @Override
    public String toString() {
        return datos.nombre();
    }
}
