package mx.sicra.fx.insumos;

import java.awt.Window;
import java.util.List;
import java.util.function.BiConsumer;
import mx.sicra.core.insumos.precios.InsumoConPrecio;
import mx.sicra.core.insumos.precios.PrecioRegistrado;
import org.jfree.chart.JFreeChart;

/**
 * Lo que la aplicación anfitriona (Pineapple) da a Precios de insumos.
 *
 * @param idInsumo insumo a mostrar al abrir (0 = ninguno), p. ej. «Ir a corregir» de Salud de datos
 * @param auditar  tras guardar o borrar (operación INSERT/UPDATE/DELETE, idPrecio), en un hilo de trabajo
 * @param imprimir PDF del historial del insumo; {@code null} = sin botón Imprimir
 */
public record OpcionesPrecios(int idInsumo, BiConsumer<String, Integer> auditar, ImpresionPrecios imprimir) {

    /** Imprime el historial de precios de un insumo; se llama en el hilo de Swing. */
    public interface ImpresionPrecios {
        /** @param grafica la gráfica en el estilo elegido por el usuario, en tema claro */
        void imprimir(Window duenio, InsumoConPrecio insumo, List<PrecioRegistrado> precios, JFreeChart grafica);
    }

    /** Sin nada del anfitrión (pruebas). */
    public static OpcionesPrecios minimas() {
        return new OpcionesPrecios(0, null, null);
    }
}
