package mx.sicra.core.proveedores;

import java.time.LocalDate;

/**
 * Un proveedor con su uso.
 *
 * @param entradas         entradas de almacén (cualquier estado)
 * @param devoluciones     devoluciones a proveedor
 * @param combustibles     compras de combustible
 * @param ultimoMovimiento fecha de la última entrada o devolución; {@code null} si no tiene
 */
public record FichaProveedor(int id, DatosProveedor datos, boolean activo, int entradas, int devoluciones,
        int combustibles, LocalDate ultimoMovimiento) {

    public String razonSocial() {
        return datos.razonSocial();
    }

    /** Movimientos que impiden borrarlo. */
    public int usos() {
        return entradas + devoluciones + combustibles;
    }

    @Override
    public String toString() {
        return datos.razonSocial();
    }
}
