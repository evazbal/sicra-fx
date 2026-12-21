package mx.sicra.fx.insumos;

import java.awt.Window;
import java.io.File;
import java.util.function.BiConsumer;

/**
 * Lo que la aplicación anfitriona (Pineapple) da al catálogo de Insumos. Los {@code BiConsumer} con ventana se
 * llaman en el hilo de Swing con la ventana del catálogo como dueña.
 *
 * @param idSeleccionar        insumo a mostrar al abrir (0 = ninguno), p. ej. «Ir a corregir» de Salud de datos
 * @param carpetaFichas        carpeta de las fichas técnicas ({@code dirfichastecnicas}); vacía = no se pueden cargar
 * @param verFicha             abre el PDF de una ficha técnica
 * @param reporte              genera un reporte Jasper por su archivo (Insumos.jasper, InsumosPorFabricante.jasper,
 *                             Inventario.jasper); {@code null} = sin reportes
 * @param catalogoIngredientes abre el catálogo de ingredientes activos (modal) y, al cerrarlo, corre el
 *                             {@code Runnable}
 * @param alGuardar            tras guardar (id, es alta), en un hilo de trabajo (auditoría)
 */
public record OpcionesInsumos(int idSeleccionar, String carpetaFichas, BiConsumer<Window, File> verFicha,
        BiConsumer<Window, String> reporte, BiConsumer<Window, Runnable> catalogoIngredientes,
        BiConsumer<Integer, Boolean> alGuardar) {

    /** Sin nada del anfitrión (pruebas). */
    public static OpcionesInsumos minimas() {
        return new OpcionesInsumos(0, null, null, null, null, null);
    }
}
