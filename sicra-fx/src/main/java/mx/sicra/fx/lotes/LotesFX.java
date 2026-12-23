package mx.sicra.fx.lotes;

import java.awt.Window;
import javafx.scene.Parent;
import mx.sicra.core.lotes.LotesDAO;
import mx.sicra.core.lotes.LotesServicio;
import mx.sicra.fx.tema.TemaVisual;
import mx.sicra.fx.base.ArranqueFX;
import mx.sicra.fx.base.VentanaFX;
import mx.sicra.fx.tema.TemaFX;

/** Punto de entrada desde Swing a Predios, lotes y melgas en JavaFX. */
public final class LotesFX {

    private LotesFX() {
    }

    private static VentanaFX abierta;
    private static LotesPantalla pantalla;

    /** Predio / lote / melga a mostrar al abrir («Ir a corregir»); los que vengan en 0 se omiten. */
    public record Destino(int idPredio, int idLote, int idMelga) {
    }

    /** Sin bloquear; una sola ventana (si ya está abierta se trae al frente). Desde el hilo de Swing. */
    public static void abrir(Window duenio, TemaVisual tema, OpcionesLotes opciones, Destino destino) {
        if (abierta != null && abierta.isDisplayable()) {
            abierta.toFront();
            if (destino != null) {
                ArranqueFX.enFX(() -> {
                    if (pantalla != null) {
                        pantalla.irA(destino);
                    }
                });
            }
            return;
        }
        ArranqueFX.asegurar();
        ArranqueFX.enFX(() -> TemaFX.aplicar(tema));
        VentanaFX v = new VentanaFX(duenio, "Predios, lotes y melgas · SiCRA", false).temaAyuda("Lotes");
        abierta = v;
        pantalla = null;
        if (opciones.alCerrar() != null) {
            v.addWindowListener(new java.awt.event.WindowAdapter() {
                @Override
                public void windowClosed(java.awt.event.WindowEvent e) {
                    opciones.alCerrar().run();
                }
            });
        }
        v.mostrar(() -> construir(opciones, destino, new LotesServicio(new LotesDAO(
                mx.sicra.core.datos.ProveedorConexion.POOL, opciones.auditar()))));
    }

    static Parent construir(OpcionesLotes opciones, Destino destino, LotesServicio servicio) {
        LotesPantalla p = new LotesPantalla(opciones, servicio);
        pantalla = p;
        VentanaFX.alCerrar(p.raiz(), p::antesDeCerrar);
        p.iniciar(destino);
        return p.raiz();
    }

    /** Para pruebas (arnés con base local): la pantalla sin ventana. */
    public static Parent paraPrueba(OpcionesLotes opciones, Destino destino, LotesServicio servicio) {
        return construir(opciones, destino, servicio);
    }
}
