package mx.sicra.core.actividades;

import java.time.LocalDate;

/**
 * Una actividad con dónde se usó.
 *
 * @param eventos         registros en eventos de melga (actividadmelgas)
 * @param distribuibles   registros en gastos distribuibles
 * @param reportesMoviles reportes desde campo (app móvil)
 * @param ultimoUso       fecha de la actividad más reciente (eventos o distribuibles), o {@code null}
 */
public record Actividad(int id, DatosActividad datos, String categoria, boolean activo, int eventos,
        int distribuibles, int reportesMoviles, LocalDate ultimoUso) {

    public String nombre() {
        return datos.nombre();
    }

    public int idCategoria() {
        return datos.idCategoria();
    }

    /** Veces usada en total. */
    public int usos() {
        return eventos + distribuibles + reportesMoviles;
    }
}
