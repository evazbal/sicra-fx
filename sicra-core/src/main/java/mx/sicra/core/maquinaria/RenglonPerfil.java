package mx.sicra.core.maquinaria;

/** Un servicio de un perfil con su criterio ({@code maquinaria_perfil_detalle}). */
public record RenglonPerfil(int id, int idPerfil, int idServicio, String servicio, CriterioMtto criterio) {
}
