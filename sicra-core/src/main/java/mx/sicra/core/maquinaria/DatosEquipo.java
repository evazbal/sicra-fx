package mx.sicra.core.maquinaria;

import java.time.LocalDate;

/**
 * Lo capturable de un equipo.
 *
 * @param estatus      ACTIVO o EN_TALLER (la baja va aparte)
 * @param vidaUtilAnios {@code null} = la del tipo en la ficha del equipo
 */
public record DatosEquipo(String noEconomico, TipoEquipo tipo, String marca, String modelo, Integer anio,
        UnidadUso unidad, EstatusEquipo estatus, LocalDate fechaAdquisicion, Double valorAdquisicion,
        Integer vidaUtilAnios, String observaciones) {
}
