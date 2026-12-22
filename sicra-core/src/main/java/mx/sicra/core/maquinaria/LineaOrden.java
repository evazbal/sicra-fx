package mx.sicra.core.maquinaria;

/** Un servicio del catálogo dentro de una orden (renglón de maquinaria_mantenimiento). */
public record LineaOrden(int id, int idServicio, String servicio) {
}
