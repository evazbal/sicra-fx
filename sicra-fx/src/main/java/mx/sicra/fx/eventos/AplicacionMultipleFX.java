package mx.sicra.fx.eventos;

import java.awt.Window;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import mx.sicra.core.eventos.LoteCampo;
import mx.sicra.fx.base.ArranqueFX;
import mx.sicra.fx.base.VentanaFX;
import mx.sicra.fx.tema.TemaFX;
import mx.sicra.fx.tema.TemaVisual;

/** Aplicación Múltiple (JavaFX): se abre desde Eventos para un lote. */
public final class AplicacionMultipleFX {

    private AplicacionMultipleFX() {
    }

    /**
     * Sin bloquear, desde el hilo de Swing.
     *
     * @param alProcesar al procesar con éxito (en el hilo de FX), p. ej. recargar las actividades en Eventos
     */
    public static void abrir(Window duenio, TemaVisual tema, OpcionesEventos opciones, LoteCampo lote,
            Runnable alProcesar) {
        ArranqueFX.asegurar();
        ArranqueFX.enFX(() -> TemaFX.aplicar(tema));
        VentanaFX v = new VentanaFX(duenio, "Aplicación Múltiple · " + lote.nombre() + " · SiCRA", false).temaAyuda("Aplicaciones");
        v.mostrar(() -> construir(opciones, lote, alProcesar));
    }

    static Parent construir(OpcionesEventos opciones, LoteCampo lote, Runnable alProcesar) throws Exception {
        FXMLLoader cargador = new FXMLLoader(AplicacionMultipleFX.class.getResource("AplicacionMultiple.fxml"));
        Parent raiz = cargador.load();
        AplicacionMultipleControlador c = cargador.getController();
        c.configurar(opciones, lote, alProcesar);
        VentanaFX.alCerrar(raiz, c::antesDeCerrar);
        return raiz;
    }
}
