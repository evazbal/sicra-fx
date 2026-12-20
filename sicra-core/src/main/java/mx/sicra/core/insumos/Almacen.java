package mx.sicra.core.insumos;

/** Almacén activo de una empresa. */
public record Almacen(int id, String nombre) {

    @Override
    public String toString() {
        return nombre;
    }
}
