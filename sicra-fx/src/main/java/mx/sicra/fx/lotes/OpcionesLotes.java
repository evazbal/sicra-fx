package mx.sicra.fx.lotes;

import java.awt.Window;
import java.time.LocalDate;
import java.util.Optional;
import java.util.function.Consumer;
import mx.sicra.core.lotes.RegistroCambios;
import mx.sicra.core.mapalotes.LoteEnMapa;

/**
 * Lo que la pantalla de Lotes recibe de quien la abre.
 *
 * @param auditar   bitácora de altas, cambios y bajas de lotes y melgas
 * @param anfitrion lo que sigue viviendo en la aplicación (pantallas Swing y reportes); null = sin esas funciones
 * @param alCerrar  al cerrarse la ventana, en el hilo de Swing; puede ser null
 */
public record OpcionesLotes(int idEmpresa, String razonSocial, RegistroCambios auditar, Anfitrion anfitrion,
        Runnable alCerrar) {

    /** Programa nutricional elegido para el lote. */
    public record ProgramaElegido(int id, String nombre, String ciclo) {
    }

    /** Todo se llama en el hilo de Swing, con la ventana de Lotes como dueña. */
    public interface Anfitrion {

        /** Selector de programa de aplicaciones (modal). */
        Optional<ProgramaElegido> elegirPrograma(Window w);

        /** Registro de vencimientos de renta del predio (modal; al volver se relee el último). */
        void registrarVencimiento(Window w, int idPredio, String predio);

        void contratos(Window w);

        /** Ver el croquis guardado o, si no hay, elegir un PDF para cargarlo; {@code alCambiar} tras guardar o borrar. */
        void verCroquis(Window w, int idLote, String lote, Runnable alCambiar);

        /** Mapa de lotes centrado en {@code idLote} (0 = todos); {@code alUbicar} si se ubica o mueve un lote. */
        void mapa(Window w, int idLote, Consumer<LoteEnMapa> alUbicar);

        void expediente(Window w, int idLote);

        void programaCosecha(Window w);

        /** Aportes semanales de hormonales, bioestimulantes y silicio; fechas null = el ciclo del lote. */
        void aportesSemanales(Window w, int idLote, LocalDate desde, LocalDate hasta);

        void diasSinNutricion(Window w, int idLote, String lote);
    }
}
