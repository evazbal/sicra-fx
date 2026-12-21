package mx.sicra.fx.programas;

import java.awt.Window;
import java.time.LocalDate;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/**
 * Lo que la aplicación anfitriona (Pineapple) da a Programas de nutrición. Los {@code BiConsumer}/{@code Consumer}
 * con ventana se llaman en el hilo de Swing con la ventana de Programas como dueña; {@link GeneradorPlantilla} se
 * llama en un hilo de trabajo.
 *
 * @param idEmpresa          empresa activa (sus programas)
 * @param reporte            genera uno de los {@link #REPORTES} del programa; {@code null} = sin reportes
 * @param balanceNutricional abre el catálogo de zonas de producción (modal) y, al cerrarlo, corre el
 *                           {@code Runnable} (se recargan las zonas)
 * @param requisiciones      abre Requisiciones de compra por aplicaciones
 * @param desdePlantilla     genera un programa desde una plantilla de protocolo; {@code null} = sin plantillas
 */
public record OpcionesProgramas(int idEmpresa, BiConsumer<Window, ReportePrograma> reporte,
        BiConsumer<Window, Runnable> balanceNutricional, Consumer<Window> requisiciones,
        GeneradorPlantilla desdePlantilla) {

    /** Los reportes del programa, en el orden de ProgNutUI (el índice + 1 es el de {@code ProgNutReportes}). */
    public static final List<String> REPORTES = List.of(
            "Aplicaciones del programa",
            "Concentrado de nutrientes por aplicación",
            "Total de insumos utilizados en el programa",
            "Semáforo de balance nutricional por aplicación",
            "Gráfico acumulado de nutrientes por ha (macros)",
            "Gráfico acumulado de nutrientes por planta (macros)",
            "Gráfico acumulado de nutrientes por ha (micros)",
            "Gráfico acumulado de nutrientes por planta (micros)");

    /** Un reporte pedido: {@code indice} 1..8 (como {@code ProgNutReportes.ejecutar}) y los datos guardados. */
    public record ReportePrograma(int indice, int idPrograma, String nombre, String variedad, String ciclo,
            int densidad) {
    }

    /** Genera el programa (cabecera + calendario de aplicaciones) y devuelve su id (≤ 0 si falló). */
    @FunctionalInterface
    public interface GeneradorPlantilla {
        int generar(int idProtocolo, String nombre, LocalDate siembra, int idZona) throws Exception;
    }

    /** Sin nada del anfitrión (pruebas). */
    public static OpcionesProgramas minimas(int idEmpresa) {
        return new OpcionesProgramas(idEmpresa, null, null, null, null);
    }
}
