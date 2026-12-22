package mx.sicra.core.gastos;

import java.time.LocalDate;

/**
 * Una actividad distribuible registrada: un gasto de Gastos Distribuibles (folio D-) o el costo de una orden de servicio
 * de Maquinaria (folio M-), con sus renglones de gasto.
 *
 * @param repartido si tiene filas de reparto a lotes guardadas
 */
public record ActividadDistribuible(int id, char origen, int boleta, LocalDate fecha, int idActividad, String concepto,
        Integer idMaquinaria, String equipo, GastoActividad gasto, boolean repartido) {

    public ActividadDistribuible {
        gasto = gasto == null ? GastoActividad.VACIO : gasto;
        equipo = equipo == null ? "" : equipo;
    }

    /** "D-231" / "M-14" (vacío en los históricos sin boleta). */
    public String folio() {
        return Folio.formato(origen, boleta);
    }

    /** Es el costo de una orden de servicio: se cambia en Maquinaria, no aquí. */
    public boolean deMaquinaria() {
        return origen == Folio.MAQUINARIA;
    }

    /** Importe total: la suma de sus renglones (la misma con que se reparte). */
    public double total() {
        return gasto.total();
    }

    /**
     * Tiene renglones capturados pero ningún reparto a lotes: su costo no llega a ningún lote (captura sin terminar o
     * guardada sin lotes). Volver a guardarla, o «Repartir de nuevo», la corrige.
     */
    public boolean sinRepartir() {
        return !gasto.vacio() && !repartido;
    }

    public CabeceraGasto cabecera() {
        return new CabeceraGasto(fecha, idActividad);
    }
}
