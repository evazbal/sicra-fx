package mx.sicra.core.mapalotes;

/**
 * Un lote activo para el mapa: su ubicación (si la tiene), cultivo y lo que se muestra en la ventanita (Ha y
 * plantas de sus melgas activas, y si tiene croquis).
 *
 * @param latitud  grados decimales (−90..90), {@code null} si aún no se ubica
 * @param longitud grados decimales (−180..180), {@code null} si aún no se ubica
 */
public record LoteEnMapa(int idLote, int idPredio, String predio, String lote, String ciclo, int idCultivo,
        String cultivo, Double latitud, Double longitud, double hectareas, long plantas, boolean tieneCroquis) {

    /** ¿Tiene latitud y longitud? */
    public boolean ubicado() {
        return latitud != null && longitud != null;
    }

    /** Etiqueta corta sobre el pin, como en SiCRA Móvil: «LOTE 3 (2026-A)». */
    public String etiqueta() {
        return lote + " (" + ciclo + ")";
    }

    /** «PREDIO | LOTE 3 (2026-A)». */
    public String nombreCompleto() {
        return predio + " | " + etiqueta();
    }

    /** El mismo lote en otra ubicación. */
    public LoteEnMapa conUbicacion(Double lat, Double lon) {
        return new LoteEnMapa(idLote, idPredio, predio, lote, ciclo, idCultivo, cultivo, lat, lon, hectareas,
                plantas, tieneCroquis);
    }

    @Override
    public String toString() {
        return nombreCompleto();
    }
}
