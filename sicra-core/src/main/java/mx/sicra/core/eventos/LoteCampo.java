package mx.sicra.core.eventos;

/**
 * Un lote del predio con lo que Eventos necesita: si está activo, si su cultivo usa inducción floral y si se
 * subdivide en melgas (si no, se captura en la melga implícita «Todo el lote»), y su programa de nutrición (de donde
 * salen las aplicaciones).
 */
public record LoteCampo(int id, int idPredio, String nombre, String ciclo, boolean activo, String cultivo,
        boolean usaInduccion, boolean subdivide, int idPrograma, String programa, String cicloPrograma) {

    public LoteCampo {
        nombre = nombre == null ? "" : nombre;
        ciclo = ciclo == null ? "" : ciclo;
        cultivo = cultivo == null ? "" : cultivo;
        programa = programa == null ? "" : programa;
        cicloPrograma = cicloPrograma == null ? "" : cicloPrograma;
    }

    @Override
    public String toString() {
        return nombre + (ciclo.isBlank() ? "" : " · " + ciclo) + (activo ? "" : " (cerrado)");
    }
}
