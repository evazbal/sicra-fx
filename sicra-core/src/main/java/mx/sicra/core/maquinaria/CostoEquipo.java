package mx.sicra.core.maquinaria;

import java.util.List;

/**
 * Costo de mantenimiento de un equipo en un periodo (RP-123, RP-128, RP-129): sus órdenes y el uso del medidor.
 *
 * @param uso horas o km del periodo según sus lecturas; {@code null} si no se puede calcular o no lleva medidor
 */
public record CostoEquipo(Equipo equipo, List<CostoOrden> ordenes, Double uso) {

    public CostoEquipo {
        ordenes = List.copyOf(ordenes);
    }

    public int servicios() {
        return ordenes.stream().mapToInt(o -> o.lineas().size()).sum();
    }

    public double manoObra() {
        return ordenes.stream().mapToDouble(o -> o.gasto().totalManoObra()).sum();
    }

    public double insumos() {
        return ordenes.stream().mapToDouble(o -> o.gasto().totalInsumos()).sum();
    }

    public double servicioExterno() {
        return ordenes.stream().mapToDouble(o -> o.gasto().totalServicios()).sum();
    }

    public double total() {
        return ordenes.stream().mapToDouble(CostoOrden::total).sum();
    }

    public long ordenes(TipoMtto tipo) {
        return ordenes.stream().filter(o -> o.orden().tipo() == tipo).count();
    }

    public double total(TipoMtto tipo) {
        return ordenes.stream().filter(o -> o.orden().tipo() == tipo).mapToDouble(CostoOrden::total).sum();
    }

    /** Costo por hora o km; {@code null} sin uso calculable. */
    public Double costoPorUso() {
        return uso == null || uso <= 0 ? null : total() / uso;
    }
}
