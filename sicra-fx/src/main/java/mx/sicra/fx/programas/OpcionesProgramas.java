package mx.sicra.fx.programas;

import java.awt.Window;
import java.time.LocalDate;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/**
 * Lo que la aplicación anfitriona (Pineapple) da a Programas de nutrición. Los {@code BiConsumer}/{@code Consumer}
 * con ventana se llaman en el hilo de Swing con la ventana de Programas como dueña; {@link GeneradorPlantilla} y
 * {@link SugeridorEtapa} se llaman en un hilo de trabajo.
 *
 * @param idEmpresa          empresa activa (sus programas)
 * @param idUsuario          usuario de SiCRA (el selector de insumos recuerda su última categoría)
 * @param reporte            genera uno de los {@link #REPORTES} del programa; {@code null} = sin reportes
 * @param balanceNutricional abre el catálogo de zonas de producción (modal) y, al cerrarlo, corre el
 *                           {@code Runnable} (se recargan las zonas)
 * @param requisiciones      abre Requisiciones de compra por aplicaciones
 * @param desdePlantilla     genera un programa desde una plantilla de protocolo; {@code null} = sin plantillas
 * @param insumos            abre el catálogo de Insumos (modal) y al cerrarlo corre el {@code Runnable}
 * @param precios            abre el catálogo de Precios (modal) y al cerrarlo corre el {@code Runnable}
 * @param mezclaObjetivo     abre la Calculadora de mezcla objetivo; {@code null} = sin calculadora
 * @param sugerirEtapa       etapa fenológica predominante de las melgas a la fecha; {@code null} = sin sugerencia
 * @param impresion          reportes (estándar / compacto / móvil) y texto de aplicaciones por id, desde lo
 *                           guardado; {@code null} = sin imprimir ni texto
 */
public record OpcionesProgramas(int idEmpresa, int idUsuario, BiConsumer<Window, ReportePrograma> reporte,
        BiConsumer<Window, Runnable> balanceNutricional, Consumer<Window> requisiciones,
        GeneradorPlantilla desdePlantilla, BiConsumer<Window, Runnable> insumos, BiConsumer<Window, Runnable> precios,
        MezclaObjetivo mezclaObjetivo, SugeridorEtapa sugerirEtapa, ImpresionAplicaciones impresion) {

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

    /** Dosis de un insumo calculada por la Calculadora de mezcla objetivo. */
    public record DosisMezcla(int idInsumo, double dosis) {
    }

    /**
     * Abre la calculadora (en el hilo de Swing); si el usuario la carga, {@code alCargar} recibe las dosis y el
     * volumen de agua (L; ≤ 0 = sin volumen) — se llama en el hilo de Swing.
     */
    @FunctionalInterface
    public interface MezclaObjetivo {
        void abrir(Window duenio, int idCultivo, BiConsumer<List<DosisMezcla>, Double> alCargar);
    }

    /** Etapa sugerida: clave de {@code cat_etapa_cultivo} y si las melgas están en etapas distintas. */
    public record EtapaSugerida(String clave, boolean heterogenea) {
    }

    /**
     * Etapa predominante (por plantas) a la {@code fecha}: de las melgas destino de la aplicación, o de las del lote
     * del programa si la aplicación es nueva ({@code idAplicacion} = 0) o va a todo el lote. {@code null} = sin datos.
     */
    @FunctionalInterface
    public interface SugeridorEtapa {
        EtapaSugerida sugerir(int idPrograma, int idAplicacion, LocalDate fecha) throws Exception;
    }

    /** Formato del reporte de aplicaciones. */
    public enum FormatoImpresion {
        /** Una página por aplicación con medidores CE/pH, ppm, alertas y melgas destino. */
        ESTANDAR,
        /** Estilo «Paquete tecnológico»: todas en una tabla. */
        COMPACTO,
        /** Tarjeta de la app móvil, una por página. */
        MOVIL
    }

    /** Reportes, texto e interpretación con IA de aplicaciones guardadas (pueden ser de varios programas). */
    public interface ImpresionAplicaciones {
        /** Genera y muestra el reporte; se llama en el hilo de Swing. */
        void imprimir(Window duenio, List<Integer> idsAplicaciones, FormatoImpresion formato);

        /** Texto plano de la aplicación (WhatsApp/correo); se llama en un hilo de trabajo. */
        String texto(int idAplicacion) throws Exception;

        /** Abre «Interpretar con IA» de la aplicación guardada; se llama en el hilo de Swing. */
        void interpretarIA(Window duenio, int idAplicacion);
    }

    /** Sin nada del anfitrión (pruebas). */
    public static OpcionesProgramas minimas(int idEmpresa) {
        return new OpcionesProgramas(idEmpresa, 0, null, null, null, null, null, null, null, null, null);
    }
}
