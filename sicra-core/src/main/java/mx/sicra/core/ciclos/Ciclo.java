package mx.sicra.core.ciclos;

/**
 * Un ciclo de cultivo (tabla {@code ciclos}) con el resumen de sus lotes.
 *
 * @param id            {@code ciclos.idCiclos}
 * @param nombre        {@code ciclos.NombreCiclo}, formato AAAA-BBBB (ej. 2025-2027)
 * @param lotes         lotes del ciclo
 * @param lotesActivos  de ellos, los activos ({@code lotes.StatusActivo = 1})
 * @param superficie    hectáreas de los lotes del ciclo
 */
public record Ciclo(int id, String nombre, int lotes, int lotesActivos, double superficie) {

    /** Ciclo recién creado, sin lotes. */
    public static Ciclo nuevo(int id, String nombre) {
        return new Ciclo(id, nombre, 0, 0, 0);
    }

    @Override
    public String toString() {
        return nombre;
    }
}
