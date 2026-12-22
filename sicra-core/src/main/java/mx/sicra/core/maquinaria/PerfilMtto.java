package mx.sicra.core.maquinaria;

/** Plantilla de planes ({@code maquinaria_perfil_mtto}); se COPIA a los equipos, editarla no los cambia. */
public record PerfilMtto(int id, DatosPerfil datos, int servicios) {

    public String nombre() {
        return datos.nombre();
    }
}
