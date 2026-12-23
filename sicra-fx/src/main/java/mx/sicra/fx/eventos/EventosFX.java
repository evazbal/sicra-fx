package mx.sicra.fx.eventos;

import java.awt.Window;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import mx.sicra.fx.base.ArranqueFX;
import mx.sicra.fx.base.VentanaFX;
import mx.sicra.fx.tema.TemaFX;
import mx.sicra.fx.tema.TemaVisual;

/** Punto de entrada desde Swing a Eventos (actividades de campo por melga) en JavaFX: la pantalla oficial. */
public final class EventosFX {

    private EventosFX() {
    }

    private static VentanaFX abierta;
    private static EventosControlador controlador;

    /**
     * Sin bloquear; una sola ventana (si ya está abierta, se trae al frente). Desde el hilo de Swing.
     *
     * @param destino dónde abrir (p. ej. «Ir a corregir» de Salud de datos); {@code null} = sin posicionar
     */
    public static void abrir(Window duenio, TemaVisual tema, OpcionesEventos opciones, Destino destino) {
        if (abierta != null && abierta.isDisplayable()) {
            abierta.toFront();
            if (destino != null) {
                ArranqueFX.enFX(() -> {
                    if (controlador != null) {
                        controlador.irA(destino);
                    }
                });
            }
            return;
        }
        ArranqueFX.asegurar();
        ArranqueFX.enFX(() -> TemaFX.aplicar(tema));
        VentanaFX v = new VentanaFX(duenio, "Eventos · actividades de campo · SiCRA", false).temaAyuda("Eventos");
        abierta = v;
        controlador = null;
        if (opciones.alCerrar() != null) {
            v.addWindowListener(new java.awt.event.WindowAdapter() {
                @Override
                public void windowClosed(java.awt.event.WindowEvent e) {
                    opciones.alCerrar().run();
                }
            });
        }
        v.mostrar(() -> construir(opciones, destino));
    }

    /** Una actividad (o solo predio/lote/melga, con idActividad 0). */
    public record Destino(int idPredio, int idLote, int idMelga, int idActividad) {
    }

    static Parent construir(OpcionesEventos opciones, Destino destino) throws Exception {
        FXMLLoader cargador = new FXMLLoader(EventosFX.class.getResource("Eventos.fxml"));
        Parent raiz = cargador.load();
        EventosControlador c = cargador.getController();
        c.configurar(opciones, destino);
        controlador = c;
        VentanaFX.alCerrar(raiz, c::antesDeCerrar);
        return raiz;
    }
}
