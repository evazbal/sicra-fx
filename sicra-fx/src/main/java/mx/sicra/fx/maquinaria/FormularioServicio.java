package mx.sicra.fx.maquinaria;

import java.util.Optional;
import javafx.beans.binding.Bindings;
import javafx.beans.binding.BooleanBinding;
import javafx.beans.binding.StringBinding;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import mx.sicra.core.maquinaria.AplicaA;
import mx.sicra.core.maquinaria.DatosServicio;
import mx.sicra.core.maquinaria.MaquinariaServicio;
import mx.sicra.core.maquinaria.ServicioMtto;
import mx.sicra.core.servicio.ErrorNegocio;

/** Estado del formulario de un servicio de mantenimiento; valida en vivo con las reglas del servicio. */
public class FormularioServicio {

    private final StringProperty nombre = new SimpleStringProperty(this, "nombre", "");
    private final StringProperty descripcion = new SimpleStringProperty(this, "descripcion", "");
    private final ObjectProperty<AplicaA> aplicaA = new SimpleObjectProperty<>(this, "aplicaA", AplicaA.TODOS);
    private final ObservableList<ServicioMtto> existentes = FXCollections.observableArrayList();
    private final ObjectProperty<ServicioMtto> original = new SimpleObjectProperty<>(this, "original");
    private final StringBinding mensaje;
    private final BooleanBinding cambiado;

    public FormularioServicio() {
        mensaje = Bindings.createStringBinding(this::calcularMensaje, nombre, descripcion, aplicaA, existentes,
                original);
        cambiado = Bindings.createBooleanBinding(() -> {
            Optional<DatosServicio> d = datos();
            return d.isPresent() && (original.get() == null || !original.get().datos().equals(d.get()));
        }, nombre, descripcion, aplicaA, original);
    }

    public void cargar(ServicioMtto s) {
        original.set(s);
        nombre.set(s == null ? "" : s.nombre());
        descripcion.set(s == null ? "" : s.datos().descripcion());
        aplicaA.set(s == null ? AplicaA.TODOS : s.datos().aplicaA());
    }

    public Optional<DatosServicio> datos() {
        try {
            return Optional.of(MaquinariaServicio.validar(new DatosServicio(nombre.get(), descripcion.get(),
                    aplicaA.get())));
        } catch (ErrorNegocio e) {
            return Optional.empty();
        }
    }

    private String calcularMensaje() {
        if (nombre.get() == null || nombre.get().isBlank()) {
            return "";
        }
        DatosServicio d;
        try {
            d = MaquinariaServicio.validar(new DatosServicio(nombre.get(), descripcion.get(), aplicaA.get()));
        } catch (ErrorNegocio e) {
            return e.getMessage();
        }
        ServicioMtto propio = original.get();
        for (ServicioMtto s : existentes) {
            if (s.nombre().equalsIgnoreCase(d.nombre()) && (propio == null || s.id() != propio.id())) {
                return "Ya existe el servicio «" + s.nombre() + "»" + (s.activo() ? "." : " (inactivo: puede reactivarlo).");
            }
        }
        return "";
    }

    public StringProperty nombreProperty() { return nombre; }
    public StringProperty descripcionProperty() { return descripcion; }
    public ObjectProperty<AplicaA> aplicaAProperty() { return aplicaA; }
    public ObservableList<ServicioMtto> existentes() { return existentes; }
    public ObjectProperty<ServicioMtto> originalProperty() { return original; }
    public StringBinding mensajeProperty() { return mensaje; }
    public BooleanBinding cambiadoProperty() { return cambiado; }
}
