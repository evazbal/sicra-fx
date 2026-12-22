package mx.sicra.core.maquinaria;

import java.time.LocalDate;

/**
 * Un equipo de la flota con sus usos.
 *
 * @param planesPorUso planes con intervalo por horas/km (dependen de la unidad)
 * @param gastos       gastos distribuibles etiquetados con el equipo (órdenes de servicio, diésel…)
 * @param ultimaLectura {@code null} si no tiene lecturas
 */
public record Equipo(int id, int idEmpresa, DatosEquipo datos, int lecturas, int planes, int planesPorUso,
        int mantenimientos, int gastos, Double ultimaLectura, LocalDate fechaUltimaLectura) {

    public String noEconomico() {
        return datos.noEconomico();
    }

    public boolean deBaja() {
        return datos.estatus() == EstatusEquipo.BAJA;
    }

    /** Registros que impiden eliminarlo. */
    public int usos() {
        return lecturas + planes + mantenimientos + gastos;
    }

    /** La unidad ya no se puede cambiar: sus lecturas o planes por uso están en ella. */
    public boolean unidadFija() {
        return lecturas > 0 || planesPorUso > 0;
    }

    /** «(4) JOHN DEERE 6403», como en los combos y reportes de Swing. */
    public String etiqueta() {
        String mm = (nulo(datos.marca()) + " " + nulo(datos.modelo())).trim();
        String ne = nulo(datos.noEconomico()).trim();
        return ((ne.isEmpty() ? "" : "(" + ne + ")") + (mm.isEmpty() ? "" : " " + mm)).trim();
    }

    private static String nulo(String s) {
        return s == null ? "" : s;
    }

    @Override
    public String toString() {
        return etiqueta();
    }
}
