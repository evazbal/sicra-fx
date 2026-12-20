package mx.sicra.fx.personal;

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
import mx.sicra.core.municipios.Municipio;
import mx.sicra.core.personal.CatalogoPersonalServicio;
import mx.sicra.core.personal.DatosEmpleado;
import mx.sicra.core.personal.FichaEmpleado;
import mx.sicra.core.personal.ResumenGrupo;
import mx.sicra.core.servicio.ErrorNegocio;

/**
 * Estado del formulario de un empleado (alta o edición). Valida en vivo con las MISMAS reglas del servicio
 * ({@link CatalogoPersonalServicio#validar}). Teléfonos con máscara «(921) 123-4567»; se guardan solo dígitos.
 * Solo propiedades de JavaFX: se prueba sin pantalla.
 */
public class FormularioEmpleado {

    private final StringProperty nombre = new SimpleStringProperty(this, "nombre", "");
    private final ObjectProperty<Municipio> municipio = new SimpleObjectProperty<>(this, "municipio");
    private final StringProperty localidad = new SimpleStringProperty(this, "localidad", "");
    private final StringProperty telParticular = new SimpleStringProperty(this, "telParticular", "");
    private final StringProperty telContacto = new SimpleStringProperty(this, "telContacto", "");
    private final StringProperty rfc = new SimpleStringProperty(this, "rfc", "");
    private final StringProperty curp = new SimpleStringProperty(this, "curp", "");
    private final ObjectProperty<ResumenGrupo> grupo = new SimpleObjectProperty<>(this, "grupo");
    private final ObjectProperty<FichaEmpleado> original = new SimpleObjectProperty<>(this, "original");

    private final ObservableList<Municipio> municipios = FXCollections.observableArrayList();
    private final ObservableList<ResumenGrupo> grupos = FXCollections.observableArrayList();

    private final StringBinding mensaje;
    private final BooleanBinding cambiado;

    public FormularioEmpleado() {
        mensaje = Bindings.createStringBinding(this::calcularMensaje, nombre, municipio, localidad, telParticular,
                telContacto, rfc, curp, grupo);
        cambiado = Bindings.createBooleanBinding(() -> {
            Optional<DatosEmpleado> d = datos();
            return d.isPresent() && (original.get() == null || !normalizado(original.get().datos()).equals(d.get()));
        }, nombre, municipio, localidad, telParticular, telContacto, rfc, curp, grupo, original);
    }

    /** Carga un empleado para editarlo, o deja el formulario vacío ({@code null}) con el grupo propuesto. */
    public void cargar(FichaEmpleado f, ResumenGrupo grupoPorDefecto) {
        original.set(f);
        nombre.set(f == null ? "" : f.nombre());
        municipio.set(f == null ? null : municipios.stream().filter(m -> m.id() == f.idMunicipio()).findFirst().orElse(null));
        localidad.set(f == null ? "" : f.localidad());
        telParticular.set(f == null ? "" : CatalogoPersonalServicio.formatoTelefono(f.telParticular()));
        telContacto.set(f == null ? "" : CatalogoPersonalServicio.formatoTelefono(f.telContacto()));
        rfc.set(f == null || f.rfc() == null ? "" : f.rfc());
        curp.set(f == null || f.curp() == null ? "" : f.curp());
        grupo.set(f == null ? grupoPorDefecto : grupos.stream().filter(g -> g.id() == f.idGrupo()).findFirst().orElse(null));
    }

    /** Lo capturado, validado y normalizado; vacío si aún no es válido. */
    public Optional<DatosEmpleado> datos() {
        try {
            return Optional.of(CatalogoPersonalServicio.validar(capturado()));
        } catch (ErrorNegocio e) {
            return Optional.empty();
        }
    }

    private DatosEmpleado capturado() {
        return new DatosEmpleado(nombre.get(), municipio.get() == null ? 0 : municipio.get().id(), localidad.get(),
                telParticular.get(), telContacto.get(), rfc.get(), curp.get(), grupo.get() == null ? 0 : grupo.get().id());
    }

    /** Lo guardado tal como quedaría al capturarlo (datos viejos que no pasan la validación, tal cual). */
    private static DatosEmpleado normalizado(DatosEmpleado d) {
        try {
            return CatalogoPersonalServicio.validar(d);
        } catch (ErrorNegocio e) {
            return d;
        }
    }

    /** Problema con lo capturado; vacío si está bien o si aún no se escribe el nombre (no regaña de entrada). */
    private String calcularMensaje() {
        if (nombre.get() == null || nombre.get().isBlank()) {
            return "";
        }
        try {
            CatalogoPersonalServicio.validar(capturado());
            return "";
        } catch (ErrorNegocio e) {
            return e.getMessage();
        }
    }

    public StringProperty nombreProperty() { return nombre; }
    public ObjectProperty<Municipio> municipioProperty() { return municipio; }
    public StringProperty localidadProperty() { return localidad; }
    public StringProperty telParticularProperty() { return telParticular; }
    public StringProperty telContactoProperty() { return telContacto; }
    public StringProperty rfcProperty() { return rfc; }
    public StringProperty curpProperty() { return curp; }
    public ObjectProperty<ResumenGrupo> grupoProperty() { return grupo; }
    public ObjectProperty<FichaEmpleado> originalProperty() { return original; }
    /** Municipios del combo (para ubicar el del empleado al cargarlo). */
    public ObservableList<Municipio> municipios() { return municipios; }
    /** Grupos del combo. */
    public ObservableList<ResumenGrupo> grupos() { return grupos; }
    public StringBinding mensajeProperty() { return mensaje; }
    /** Válido y distinto de lo guardado (o nuevo): habilita Guardar. */
    public BooleanBinding cambiadoProperty() { return cambiado; }
}
