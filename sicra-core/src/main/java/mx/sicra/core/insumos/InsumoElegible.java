package mx.sicra.core.insumos;

/**
 * Un insumo activo para elegirlo, con su existencia (global o del almacén consultado) y su ÚLTIMO precio.
 *
 * @param unidad   abreviatura de la unidad de medida («L», «kg»); '' si no está especificada
 * @param idPrecio id del último precio ({@code precioinsumos}); {@code null} si nunca se registró precio
 * @param precio   último precio; {@code null} si no hay
 */
public record InsumoElegible(int id, String nombre, String categoria, String marca, double existencia, String unidad,
        Integer idPrecio, Double precio) {

    public boolean tienePrecio() {
        return idPrecio != null;
    }

    @Override
    public String toString() {
        return nombre;
    }
}
