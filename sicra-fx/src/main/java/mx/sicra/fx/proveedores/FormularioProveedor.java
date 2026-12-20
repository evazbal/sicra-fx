package mx.sicra.fx.proveedores;

import java.util.Optional;
import javafx.beans.Observable;
import javafx.beans.binding.Bindings;
import javafx.beans.binding.BooleanBinding;
import javafx.beans.binding.StringBinding;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import mx.sicra.core.proveedores.DatosProveedor;
import mx.sicra.core.proveedores.FichaProveedor;
import mx.sicra.core.proveedores.ProveedoresServicio;
import mx.sicra.core.servicio.ErrorNegocio;

/**
 * Estado del formulario de un proveedor (alta o edición). Valida en vivo con las MISMAS reglas del servicio
 * ({@link ProveedoresServicio#validar}) y avisa si la razón social o el RFC ya son de otro proveedor (con la
 * lista {@link #existentes()}). Solo propiedades de JavaFX: se prueba sin pantalla.
 */
public class FormularioProveedor {

    private final StringProperty razonSocial = new SimpleStringProperty(this, "razonSocial", "");
    private final StringProperty rfc = new SimpleStringProperty(this, "rfc", "");
    private final StringProperty direccion = new SimpleStringProperty(this, "direccion", "");
    private final StringProperty telOficina1 = new SimpleStringProperty(this, "telOficina1", "");
    private final StringProperty telOficina2 = new SimpleStringProperty(this, "telOficina2", "");
    private final StringProperty correoEmpresa = new SimpleStringProperty(this, "correoEmpresa", "");
    private final StringProperty contacto = new SimpleStringProperty(this, "contacto", "");
    private final StringProperty telContacto = new SimpleStringProperty(this, "telContacto", "");
    private final StringProperty correoContacto = new SimpleStringProperty(this, "correoContacto", "");
    private final StringProperty notas = new SimpleStringProperty(this, "notas", "");
    private final ObjectProperty<FichaProveedor> original = new SimpleObjectProperty<>(this, "original");
    private final ObservableList<FichaProveedor> existentes = FXCollections.observableArrayList();

    private final StringBinding mensaje;
    private final BooleanBinding cambiado;

    public FormularioProveedor() {
        Observable[] todo = {razonSocial, rfc, direccion, telOficina1, telOficina2, correoEmpresa, contacto,
            telContacto, correoContacto, notas, original, existentes};
        mensaje = Bindings.createStringBinding(this::calcularMensaje, todo);
        cambiado = Bindings.createBooleanBinding(() -> {
            Optional<DatosProveedor> d = datos();
            return d.isPresent() && (original.get() == null || !normalizado(original.get().datos()).equals(d.get()));
        }, todo);
    }

    /** Carga un proveedor para editarlo, o deja el formulario vacío ({@code null}). */
    public void cargar(FichaProveedor f) {
        original.set(f);
        DatosProveedor d = f == null ? null : f.datos();
        razonSocial.set(d == null ? "" : d.razonSocial());
        rfc.set(d == null || d.rfc() == null ? "" : d.rfc());
        direccion.set(d == null ? "" : d.direccion());
        telOficina1.set(d == null ? "" : ProveedoresServicio.formatoTelefono(d.telOficina1()));
        telOficina2.set(d == null ? "" : ProveedoresServicio.formatoTelefono(d.telOficina2()));
        correoEmpresa.set(d == null ? "" : d.correoEmpresa());
        contacto.set(d == null ? "" : d.contacto());
        telContacto.set(d == null ? "" : ProveedoresServicio.formatoTelefono(d.telContacto()));
        correoContacto.set(d == null ? "" : d.correoContacto());
        notas.set(d == null || d.notas() == null ? "" : d.notas());
    }

    /** Lo capturado, validado y normalizado; vacío si aún no es válido o se repite. */
    public Optional<DatosProveedor> datos() {
        try {
            DatosProveedor d = ProveedoresServicio.validar(capturado());
            return repetido(d).isEmpty() ? Optional.of(d) : Optional.empty();
        } catch (ErrorNegocio e) {
            return Optional.empty();
        }
    }

    private DatosProveedor capturado() {
        return new DatosProveedor(razonSocial.get(), rfc.get(), direccion.get(), telOficina1.get(),
                telOficina2.get(), correoEmpresa.get(), contacto.get(), telContacto.get(), correoContacto.get(),
                notas.get());
    }

    /** «Ya existe…» si la razón social o el RFC son de otro proveedor; '' si no. */
    private String repetido(DatosProveedor d) {
        int propio = original.get() == null ? 0 : original.get().id();
        for (FichaProveedor o : existentes) {
            if (o.id() == propio) {
                continue;
            }
            if (o.razonSocial().equalsIgnoreCase(d.razonSocial())) {
                return "Ya existe el proveedor " + o.razonSocial()
                        + (o.activo() ? "." : " (dado de baja: puede reactivarlo).");
            }
            if (d.rfc() != null && d.rfc().equalsIgnoreCase(o.datos().rfc())) {
                return "El RFC " + d.rfc() + " ya es de " + o.razonSocial() + ".";
            }
        }
        return "";
    }

    private static DatosProveedor normalizado(DatosProveedor d) {
        try {
            return ProveedoresServicio.validar(d);
        } catch (ErrorNegocio e) {
            return d;
        }
    }

    /** Problema con lo capturado; vacío si está bien o si aún no se escribe la razón social. */
    private String calcularMensaje() {
        if (razonSocial.get() == null || razonSocial.get().isBlank()) {
            return "";
        }
        try {
            return repetido(ProveedoresServicio.validar(capturado()));
        } catch (ErrorNegocio e) {
            return e.getMessage();
        }
    }

    public StringProperty razonSocialProperty() { return razonSocial; }
    public StringProperty rfcProperty() { return rfc; }
    public StringProperty direccionProperty() { return direccion; }
    public StringProperty telOficina1Property() { return telOficina1; }
    public StringProperty telOficina2Property() { return telOficina2; }
    public StringProperty correoEmpresaProperty() { return correoEmpresa; }
    public StringProperty contactoProperty() { return contacto; }
    public StringProperty telContactoProperty() { return telContacto; }
    public StringProperty correoContactoProperty() { return correoContacto; }
    public StringProperty notasProperty() { return notas; }
    public ObjectProperty<FichaProveedor> originalProperty() { return original; }
    /** Todos los proveedores (activos y de baja), para avisar de repetidos en vivo. */
    public ObservableList<FichaProveedor> existentes() { return existentes; }
    public StringBinding mensajeProperty() { return mensaje; }
    /** Válido, sin repetir y distinto de lo guardado (o nuevo): habilita Guardar. */
    public BooleanBinding cambiadoProperty() { return cambiado; }
}
