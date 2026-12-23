package mx.sicra.fx.eventos;

import java.awt.Window;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import mx.sicra.core.eventos.LoteCampo;
import mx.sicra.fx.base.ArranqueFX;
import mx.sicra.fx.base.VentanaFX;
import mx.sicra.fx.tema.TemaFX;
import mx.sicra.fx.tema.TemaVisual;

/** Orden técnica (JavaFX): historial del lote con reimprimir y alta de la orden nueva. Se abre desde Eventos. */
public final class OrdenTecnicaFX {

    private OrdenTecnicaFX() {
    }

    /** Sin bloquear, desde el hilo de Swing. */
    public static void abrir(Window duenio, TemaVisual tema, OpcionesEventos opciones, LoteCampo lote) {
        ArranqueFX.asegurar();
        ArranqueFX.enFX(() -> TemaFX.aplicar(tema));
        VentanaFX v = new VentanaFX(duenio, "Orden técnica · " + lote.nombre() + " · SiCRA", false);
        v.mostrar(() -> construir(opciones, lote));
    }

    static Parent construir(OpcionesEventos opciones, LoteCampo lote) throws Exception {
        FXMLLoader cargador = new FXMLLoader(OrdenTecnicaFX.class.getResource("OrdenTecnica.fxml"));
        Parent raiz = cargador.load();
        OrdenTecnicaControlador c = cargador.getController();
        c.configurar(opciones, lote);
        return raiz;
    }
}
