package mx.sicra.fx.tren;

import java.awt.Window;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * Lo que el Tren de seguimiento necesita de quien lo abre.
 *
 * @param idEmpresa empresa activa
 * @param empresa   razón social, para el título
 * @param idUsuario quien consulta (recuerda su referencia de demanda)
 * @param anfitrion lo que sigue en Swing (aporte nutrimental, IA, reportes, Lotes); null = solo el tren
 * @param alCerrar  al cerrar la ventana; puede ser null
 */
public record OpcionesTren(int idEmpresa, String empresa, int idUsuario, Anfitrion anfitrion, Runnable alCerrar) {

    /** Referencia de demanda (extracción, BioBalance) contra la que se compara el aporte de un cultivo. */
    public record Referencia(int id, int idCultivo, String cultivo, String nombre, boolean predeterminada) {
    }

    /** Un nutriente del aporte de una melga: A aplicado, B esperado a su etapa, C lo que cubre el suelo. */
    public record Nutriente(String elemento, double aplicado, double esperado, double suelo, double pctAplicado,
            double pctCorregido, String estado) {
    }

    /**
     * Congruencia del aporte nutrimental de una melga contra lo esperado a su etapa.
     *
     * @param estado ADECUADO, DEFICIENTE, EXCESO o SIN_DATOS
     * @param suelo  de dónde salió la corrección por aporte del suelo (texto para el detalle)
     */
    public record Aporte(boolean calculable, String motivo, String resumen, String estado, int edadDias,
            double pctCiclo, String suelo, List<Nutriente> nutrientes) {
    }

    /** Una interpretación del tren guardada en el historial. */
    public record Interpretacion(int id, LocalDateTime fecha, int melgas, int enAlerta) {
    }

    /**
     * Lo que vive en Swing. Los datos ({@code referencias} … {@code iaHabilitada}) se piden desde un hilo de fondo;
     * las ventanas ({@code aportePdf} … {@code abrirMelga}), en el hilo de Swing.
     */
    public interface Anfitrion {

        /** Referencias de los cultivos dados, por cultivo y la predeterminada primero. */
        List<Referencia> referencias(Collection<Integer> idCultivos) throws Exception;

        /** La última referencia que eligió el usuario; null si ninguna. */
        Integer referenciaPreferida(int idUsuario) throws Exception;

        void recordarReferencia(int idUsuario, int idReferencia) throws Exception;

        /** La deja como predeterminada de su cultivo (también la usa la interpretación con IA). */
        void fijarPredeterminada(int idReferencia, int idCultivo) throws Exception;

        /** Aporte de cada melga activa de la empresa (idMelga → aporte), contra la referencia de cada cultivo. */
        Map<Integer, Aporte> aportes(Map<Integer, Integer> referenciaPorCultivo) throws Exception;

        /** Historial de interpretaciones de la empresa, la más reciente primero. */
        List<Interpretacion> interpretaciones() throws Exception;

        /** Texto de una interpretación guardada; null si ya no existe. */
        String textoInterpretacion(int id) throws Exception;

        boolean iaHabilitada();

        /** Reporte «Aporte vs etapa» por melga (no consume IA). */
        void aportePdf(Window w, Map<Integer, Integer> referenciaPorCultivo);

        /** Interpreta el tren con IA, lo guarda en el historial y muestra el PDF; regresa al terminar. */
        void interpretar(Window w, Map<Integer, Integer> referenciaPorCultivo);

        /** El PDF de una interpretación del historial, sin volver a llamar a la IA. */
        void verInterpretacion(Window w, int id);

        /** Bitácora de verificaciones de IA del tren, con la interpretación dada marcada (0 = ninguna). */
        void verificaciones(Window w, int idInterpretacion);

        /** La melga en Predios, lotes y melgas. */
        void abrirMelga(Window w, int idPredio, int idLote, int idMelga);
    }
}
