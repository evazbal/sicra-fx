package mx.sicra.core.insumos;

import java.util.List;

/**
 * Qué insumos ofrece el selector.
 *
 * @param categorias         las que admite la pantalla; vacía = todas
 * @param idEmpresa          empresa (para almacenes); 0 = sin almacenes (existencia global de {@code insumos})
 * @param idAlmacen          almacén cuya existencia se muestra; 0 = global (suma de los almacenes activos de la
 *                           empresa, o la existencia de {@code insumos} si no hay empresa)
 * @param soloConExistencia  solo los que tienen existencia &gt; 0 (Salidas de almacén)
 */
public record ConsultaInsumos(List<String> categorias, int idEmpresa, int idAlmacen, boolean soloConExistencia) {

    public ConsultaInsumos {
        categorias = List.copyOf(categorias);
    }

    public ConsultaInsumos conAlmacen(int otroAlmacen) {
        return new ConsultaInsumos(categorias, idEmpresa, otroAlmacen, soloConExistencia);
    }
}
