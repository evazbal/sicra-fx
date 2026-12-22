package mx.sicra.core.eventos;

import java.util.List;

/**
 * Mano de obra, insumos capturados a mano y aplicaciones (con sus insumos) de una actividad.
 * {@link #insumos()} trae SOLO los capturados a mano (y los repartidos por Aplicación Múltiple).
 */
public record CapturaActividad(List<RenglonPersona> personas, List<RenglonInsumoCampo> insumos,
        List<RenglonAplicacion> aplicaciones) {

    public static final CapturaActividad VACIA = new CapturaActividad(List.of(), List.of(), List.of());

    public CapturaActividad {
        personas = List.copyOf(personas);
        insumos = List.copyOf(insumos);
        aplicaciones = List.copyOf(aplicaciones);
    }

    public double totalManoObra() {
        return personas.stream().mapToDouble(RenglonPersona::importe).sum();
    }

    public double totalInsumos() {
        return insumos.stream().mapToDouble(RenglonInsumoCampo::importe).sum();
    }

    public double totalAplicaciones() {
        return aplicaciones.stream().mapToDouble(RenglonAplicacion::importe).sum();
    }

    public double total() {
        return totalManoObra() + totalInsumos() + totalAplicaciones();
    }

    public boolean vacia() {
        return personas.isEmpty() && insumos.isEmpty() && aplicaciones.isEmpty();
    }
}
