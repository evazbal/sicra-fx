package mx.sicra.core.movil;

/**
 * Una melga trabajada en el reporte.
 *
 * @param id         idReporteMelga (0 = nueva)
 * @param nombre     «PREDIO › LOTE › CICLO › MELGA»
 * @param porcentaje parte de la melga trabajada, 1 a 100 (sus plantas cuentan en esa proporción)
 */
public record MelgaReportada(int id, int idMelga, String nombre, double superficie, int plantas, int porcentaje) {

    public MelgaReportada {
        nombre = nombre == null ? "" : nombre;
    }

    public MelgaReportada conPorcentaje(int p) {
        return new MelgaReportada(id, idMelga, nombre, superficie, plantas, p);
    }

    boolean mismoContenido(MelgaReportada o) {
        return id == o.id && idMelga == o.idMelga && porcentaje == o.porcentaje;
    }
}
