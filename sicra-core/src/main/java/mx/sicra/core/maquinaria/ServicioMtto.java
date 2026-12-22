package mx.sicra.core.maquinaria;

/** Un servicio del catálogo global de mantenimiento con sus usos. */
public record ServicioMtto(int id, DatosServicio datos, boolean activo, int planes, int mantenimientos, int perfiles) {

    public String nombre() {
        return datos.nombre();
    }

    public int usos() {
        return planes + mantenimientos + perfiles;
    }

    @Override
    public String toString() {
        return datos.nombre();
    }
}
