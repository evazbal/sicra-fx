package mx.sicra.fx.mapalotes;

import java.awt.Window;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import mx.sicra.core.mapalotes.LoteEnMapa;

/**
 * Lo que la aplicación anfitriona (Pineapple) da al Mapa de lotes.
 *
 * @param idLoteResaltar        lote a centrar y resaltar al abrir (0 = ninguno: se ven todos)
 * @param puedeUbicar           el usuario puede fijar o mover la ubicación de los lotes
 * @param puedeConfigurarLlave  el usuario (administrador) puede capturar la llave de la imagen satelital
 * @param verCroquis            abre el croquis del lote (Swing: se llama en el hilo de Swing, con la ventana del
 *                              mapa como dueña)
 * @param alGuardarUbicacion    tras guardar una ubicación, con el lote ya ubicado (auditoría, refrescar
 *                              LotesUI); en un hilo de trabajo
 * @param exportarPdf           arma el PDF de la vista actual y lo muestra (botón «PDF»); se llama en el hilo de
 *                              Swing con la ventana del mapa como dueña; {@code null} = sin botón
 */
public record OpcionesMapaLotes(int idEmpresa, String empresa, int idLoteResaltar, boolean puedeUbicar,
        boolean puedeConfigurarLlave, BiConsumer<Window, Integer> verCroquis, Consumer<LoteEnMapa> alGuardarUbicacion,
        BiConsumer<Window, CapturaMapa> exportarPdf) {
}
