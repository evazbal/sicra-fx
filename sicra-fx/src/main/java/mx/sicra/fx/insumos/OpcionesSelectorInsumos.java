package mx.sicra.fx.insumos;

import java.util.List;
import java.util.Set;

/**
 * Cómo se abre el selector de insumos desde una pantalla.
 *
 * @param categorias         las que admite la pantalla (vacía = todas)
 * @param idEmpresa          para el combo de almacén; 0 = sin almacenes (existencia general)
 * @param idAlmacen          almacén inicial; 0 = Global
 * @param conAlmacenes       muestra el combo de almacén
 * @param almacenBloqueado   el combo queda fijo en {@code idAlmacen} (Salidas, Ajuste de inventario)
 * @param soloConExistencia  solo con existencia &gt; 0 (Salidas)
 * @param varios             casillas para elegir varios; {@code false} = elige UNO (doble clic / Enter)
 * @param requierePrecio     los que no tienen precio no se pueden elegir (la pantalla guarda costo)
 * @param yaAgregados        ids que la pantalla ya tiene: se marcan «ya agregado» (se pueden volver a elegir)
 * @param pantalla           clave para recordar la última categoría (p. ej. «EventosUI»)
 * @param idUsuario          usuario de SiCRA, para recordar por usuario
 */
public record OpcionesSelectorInsumos(List<String> categorias, int idEmpresa, int idAlmacen, boolean conAlmacenes,
        boolean almacenBloqueado, boolean soloConExistencia, boolean varios, boolean requierePrecio,
        Set<Integer> yaAgregados, String pantalla, int idUsuario) {

    public OpcionesSelectorInsumos {
        categorias = List.copyOf(categorias);
        yaAgregados = Set.copyOf(yaAgregados);
    }
}
