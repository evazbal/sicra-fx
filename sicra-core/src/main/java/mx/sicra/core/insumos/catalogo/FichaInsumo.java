package mx.sicra.core.insumos.catalogo;

/**
 * Un insumo guardado.
 *
 * @param fichaTecnica nombre del PDF en la carpeta de fichas técnicas, o {@code null}
 * @param ultimoPrecio el último (por fecha y, en empate, el último registrado), o {@code null} sin precio
 */
public record FichaInsumo(int id, DatosInsumo datos, String fichaTecnica, boolean activo, PrecioInsumo ultimoPrecio) {

    public boolean tieneFicha() {
        return fichaTecnica != null && !fichaTecnica.isBlank();
    }
}
