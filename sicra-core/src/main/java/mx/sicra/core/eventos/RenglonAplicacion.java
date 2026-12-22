package mx.sicra.core.eventos;

import java.util.List;

/**
 * Una aplicación del programa de nutrición hecha en la actividad, con sus insumos (dosis × unidades).
 *
 * @param id       idAplicacionesActividades (0 = nueva)
 * @param unidades unidades aplicadas (p. ej. hectáreas o tanques)
 * @param costo    costo de UNA unidad de la aplicación, guardado al agregarla
 */
public record RenglonAplicacion(int id, int idAplicacion, String descripcion, double unidades, double costo,
        List<RenglonInsumoCampo> insumos) {

    public RenglonAplicacion {
        descripcion = descripcion == null ? "" : descripcion;
        insumos = List.copyOf(insumos);
    }

    public double importe() {
        return costo * unidades;
    }

    /** Con otras unidades: sus insumos se recalculan con la misma fracción. */
    public RenglonAplicacion conUnidades(double u) {
        return new RenglonAplicacion(id, idAplicacion, descripcion, u, costo,
                insumos.stream().map(i -> i.conFraccion(u)).toList());
    }
}
