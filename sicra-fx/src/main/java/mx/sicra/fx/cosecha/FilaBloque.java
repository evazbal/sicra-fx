package mx.sicra.fx.cosecha;

import java.util.List;
import javafx.beans.Observable;
import javafx.beans.binding.Bindings;
import javafx.beans.binding.DoubleBinding;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import mx.sicra.core.cosecha.Bloque;
import mx.sicra.core.cosecha.CalculoCosecha;
import mx.sicra.core.cosecha.TamanoFruta;

/** Un bloque del embarque en la tabla editable. La ubicación (melga) se cambia con «Cambiar melga…». */
final class FilaBloque {

    /** Melga elegida con su lote y predio. */
    record Ubicacion(int idPredio, String predio, int idLote, String lote, int idCultivo, int idMelga, String melga) {
    }

    final int id;
    Ubicacion ubicacion;
    final StringProperty predio = new SimpleStringProperty();
    final StringProperty lote = new SimpleStringProperty();
    final StringProperty melga = new SimpleStringProperty();
    final ObjectProperty<TamanoFruta> tamano = new SimpleObjectProperty<>();
    final ObjectProperty<Number> estibas = new SimpleObjectProperty<>(0.0);
    final ObjectProperty<Number> alto = new SimpleObjectProperty<>(0.0);
    final ObjectProperty<Number> tendido = new SimpleObjectProperty<>(0);
    final BooleanProperty ultimo = new SimpleBooleanProperty();
    /** Piezas del bloque: la fórmula única del núcleo. */
    final DoubleBinding piezas = Bindings.createDoubleBinding(() -> CalculoCosecha.piezas(num(estibas), num(alto),
            (int) num(tendido)), estibas, alto, tendido);

    FilaBloque(int id, Ubicacion u) {
        this.id = id;
        ubicar(u);
    }

    void ubicar(Ubicacion u) {
        ubicacion = u;
        predio.set(u.predio());
        lote.set(u.lote());
        melga.set(u.melga());
    }

    static FilaBloque de(Bloque b, List<TamanoFruta> tamanos) {
        FilaBloque f = new FilaBloque(b.id(), new Ubicacion(b.idPredio(), b.predio(), b.idLote(), b.lote(),
                b.idCultivo(), b.idMelga(), b.melga()));
        f.tamano.set(tamano(b.tamano(), tamanos));
        f.estibas.set(b.estibas());
        f.alto.set(b.altoEstiba());
        f.tendido.set(b.piezasPorTendido());
        f.ultimo.set(b.ultimoCorte());
        return f;
    }

    /** El tamaño del catálogo con esa clave; si ya no está activo, uno con la clave tal cual (no se pierde). */
    static TamanoFruta tamano(String clave, List<TamanoFruta> tamanos) {
        if (clave == null || clave.isBlank()) {
            return null;
        }
        return tamanos.stream().filter(t -> t.clave().equals(clave)).findFirst()
                .orElse(new TamanoFruta(clave, clave));
    }

    Bloque registro() {
        Ubicacion u = ubicacion;
        TamanoFruta t = tamano.get();
        return new Bloque(id, u.idMelga(), u.melga(), u.idLote(), u.lote(), u.idPredio(), u.predio(), u.idCultivo(),
                t == null ? "" : t.clave(), num(estibas), num(alto), (int) num(tendido), ultimo.get());
    }

    Observable[] propiedades() {
        return new Observable[]{tamano, estibas, alto, tendido, ultimo, melga};
    }

    private static double num(ObjectProperty<Number> p) {
        return p.get() == null ? 0 : p.get().doubleValue();
    }
}
