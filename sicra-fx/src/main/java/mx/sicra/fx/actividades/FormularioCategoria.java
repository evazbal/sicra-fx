package mx.sicra.fx.actividades;

import java.util.Optional;
import javafx.beans.Observable;
import javafx.beans.binding.Bindings;
import javafx.beans.binding.BooleanBinding;
import javafx.beans.binding.StringBinding;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import mx.sicra.core.actividades.Categoria;
import mx.sicra.core.actividades.CategoriasServicio;
import mx.sicra.core.actividades.DatosCategoria;
import mx.sicra.core.servicio.ErrorNegocio;

/**
 * Formulario de una categoría de inversión: valida en vivo con las reglas del servicio, avisa de nombres
 * repetidos y bloquea «Distribuible» cuando sus actividades ya se usaron.
 */
public class FormularioCategoria {

    private final StringProperty nombre = new SimpleStringProperty(this, "nombre", "");
    private final StringProperty descripcion = new SimpleStringProperty(this, "descripcion", "");
    private final BooleanProperty distribuible = new SimpleBooleanProperty(this, "distribuible");
    private final ObjectProperty<Categoria> original = new SimpleObjectProperty<>(this, "original");
    private final ObservableList<Categoria> existentes = FXCollections.observableArrayList();

    private final StringBinding mensaje;
    private final BooleanBinding cambiado;
    private final BooleanBinding distribuibleEditable;
    private final StringBinding ayudaDistribuible;

    public FormularioCategoria() {
        Observable[] todo = {nombre, descripcion, distribuible, original, existentes};
        mensaje = Bindings.createStringBinding(this::calcularMensaje, todo);
        cambiado = Bindings.createBooleanBinding(() -> {
            Optional<DatosCategoria> d = datos();
            return d.isPresent() && (original.get() == null || !normalizado(original.get().datos()).equals(d.get()));
        }, todo);
        distribuibleEditable = Bindings.createBooleanBinding(() -> original.get() == null || original.get().usos() == 0, original);
        ayudaDistribuible = Bindings.createStringBinding(() -> {
            Categoria c = original.get();
            if (c != null && c.usos() > 0) {
                return "Ya no se cambia: sus actividades se usaron " + c.usos() + (c.usos() == 1 ? " vez." : " veces.");
            }
            return "Sus actividades son gastos generales que se reparten entre los lotes (no se cargan a una melga).";
        }, original);
    }

    public void cargar(Categoria c) {
        original.set(c);
        nombre.set(c == null ? "" : c.nombre());
        descripcion.set(c == null ? "" : c.datos().descripcion());
        distribuible.set(c != null && c.distribuible());
    }

    public Optional<DatosCategoria> datos() {
        try {
            DatosCategoria d = CategoriasServicio.validar(capturado());
            return repetido(d).isEmpty() ? Optional.of(d) : Optional.empty();
        } catch (ErrorNegocio e) {
            return Optional.empty();
        }
    }

    private DatosCategoria capturado() {
        return new DatosCategoria(nombre.get(), descripcion.get(), distribuible.get());
    }

    private String repetido(DatosCategoria d) {
        int propio = original.get() == null ? 0 : original.get().id();
        return existentes.stream().filter(c -> c.id() != propio && c.nombre().equalsIgnoreCase(d.nombre())).findFirst()
                .map(c -> "Ya existe la categoría " + c.nombre() + (c.activo() ? "." : " (dada de baja: puede reactivarla)."))
                .orElse("");
    }

    private static DatosCategoria normalizado(DatosCategoria d) {
        try {
            return CategoriasServicio.validar(d);
        } catch (ErrorNegocio e) {
            return d;
        }
    }

    private String calcularMensaje() {
        if (nombre.get() == null || nombre.get().isBlank()) {
            return "";
        }
        try {
            return repetido(CategoriasServicio.validar(capturado()));
        } catch (ErrorNegocio e) {
            return e.getMessage();
        }
    }

    public StringProperty nombreProperty() { return nombre; }
    public StringProperty descripcionProperty() { return descripcion; }
    public BooleanProperty distribuibleProperty() { return distribuible; }
    public ObjectProperty<Categoria> originalProperty() { return original; }
    public ObservableList<Categoria> existentes() { return existentes; }
    public StringBinding mensajeProperty() { return mensaje; }
    public BooleanBinding cambiadoProperty() { return cambiado; }
    public BooleanBinding distribuibleEditableProperty() { return distribuibleEditable; }
    public StringBinding ayudaDistribuibleProperty() { return ayudaDistribuible; }
}
