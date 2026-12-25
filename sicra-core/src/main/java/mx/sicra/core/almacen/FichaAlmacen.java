package mx.sicra.core.almacen;

/** Un almacén de la empresa con cuántos insumos tienen existencia en él. */
public record FichaAlmacen(int id, String nombre, String ubicacion, boolean activo, int insumosConExistencia) {

    @Override
    public String toString() {
        return nombre;
    }
}
