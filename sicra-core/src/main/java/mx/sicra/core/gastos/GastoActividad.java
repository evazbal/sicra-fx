package mx.sicra.core.gastos;

import java.util.List;

/** Los tres bloques de gasto de una actividad distribuible (o de una orden de servicio de Maquinaria). */
public record GastoActividad(List<RenglonManoObra> manoObra, List<RenglonInsumo> insumos,
        List<RenglonServicio> servicios) {

    public static final GastoActividad VACIO = new GastoActividad(List.of(), List.of(), List.of());

    public GastoActividad {
        manoObra = List.copyOf(manoObra);
        insumos = List.copyOf(insumos);
        servicios = List.copyOf(servicios);
    }

    public double totalManoObra() {
        return manoObra.stream().mapToDouble(RenglonManoObra::importe).sum();
    }

    public double totalInsumos() {
        return insumos.stream().mapToDouble(RenglonInsumo::importe).sum();
    }

    public double totalServicios() {
        return servicios.stream().mapToDouble(RenglonServicio::importe).sum();
    }

    public double total() {
        return totalManoObra() + totalInsumos() + totalServicios();
    }

    public boolean vacio() {
        return manoObra.isEmpty() && insumos.isEmpty() && servicios.isEmpty();
    }
}
