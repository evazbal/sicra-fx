package mx.sicra.fx.variedades;

import java.util.Optional;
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
import mx.sicra.core.cultivos.Cultivo;
import mx.sicra.core.servicio.ErrorNegocio;
import mx.sicra.core.variedades.DatosVariedad;
import mx.sicra.core.variedades.TipoVariedad;
import mx.sicra.core.variedades.Variedad;
import mx.sicra.core.variedades.VariedadServicio;

/**
 * Estado del formulario de una variedad (alta o edición), compartido por el catálogo y por el alta rápida del
 * selector. Valida en vivo con las MISMAS reglas del servicio ({@link VariedadServicio#validar}) más el
 * nombre repetido contra la lista cargada. Solo propiedades de JavaFX: se prueba sin pantalla.
 */
public class FormularioVariedad {

    private final StringProperty nombre = new SimpleStringProperty(this, "nombre", "");
    private final ObjectProperty<Cultivo> cultivo = new SimpleObjectProperty<>(this, "cultivo");
    private final ObjectProperty<TipoVariedad> tipo = new SimpleObjectProperty<>(this, "tipo", TipoVariedad.VARIEDAD);
    private final StringProperty obtentor = new SimpleStringProperty(this, "obtentor", "");
    private final StringProperty dias = new SimpleStringProperty(this, "dias", "");
    /** El cultivo no se puede cambiar (variedad en uso por melgas o etapas, o selector de un lote). */
    private final BooleanProperty cultivoBloqueado = new SimpleBooleanProperty(this, "cultivoBloqueado");

    /** Variedades existentes, para avisar si el nombre ya existe en el cultivo. */
    private final ObservableList<Variedad> existentes = FXCollections.observableArrayList();
    private final ObjectProperty<Variedad> original = new SimpleObjectProperty<>(this, "original");

    private final StringBinding mensaje;
    private final BooleanBinding cambiado;

    public FormularioVariedad() {
        mensaje = Bindings.createStringBinding(this::calcularMensaje, nombre, cultivo, tipo, obtentor, dias,
                existentes, original);
        cambiado = Bindings.createBooleanBinding(() -> {
            Optional<DatosVariedad> d = datos();
            return d.isPresent() && (original.get() == null || !original.get().datos().equals(d.get()));
        }, nombre, cultivo, tipo, obtentor, dias, original);
    }

    /** Carga una variedad para editarla, o deja el formulario vacío ({@code null}) con el cultivo dado. */
    public void cargar(Variedad v, Cultivo cultivoPorDefecto) {
        original.set(v);
        nombre.set(v == null ? "" : v.nombre());
        tipo.set(v == null ? TipoVariedad.VARIEDAD : v.tipo());
        obtentor.set(v == null || v.obtentor() == null ? "" : v.obtentor());
        dias.set(v == null || v.diasAMadurez() == null ? "" : String.valueOf(v.diasAMadurez()));
        cultivo.set(v == null ? cultivoPorDefecto : buscarCultivo(v.idCultivo(), cultivoPorDefecto));
    }

    private Cultivo buscarCultivo(int id, Cultivo respaldo) {
        // El combo tiene los objetos Cultivo; aquí basta uno con el mismo id (el record compara por valor).
        return respaldo != null && respaldo.id() == id ? respaldo : catalogo.stream()
                .filter(c -> c.id() == id).findFirst().orElse(respaldo);
    }

    private final ObservableList<Cultivo> catalogo = FXCollections.observableArrayList();

    /** Los cultivos del combo (para reconocer el cultivo de la variedad cargada). */
    public ObservableList<Cultivo> catalogo() {
        return catalogo;
    }

    /** Lo capturado, validado y normalizado; vacío si aún no es válido. */
    public Optional<DatosVariedad> datos() {
        try {
            return Optional.of(VariedadServicio.validar(capturado()));
        } catch (ErrorNegocio | NumberFormatException e) {
            return Optional.empty();
        }
    }

    private DatosVariedad capturado() {
        String d = dias.get() == null ? "" : dias.get().trim();
        return new DatosVariedad(nombre.get(), cultivo.get() == null ? 0 : cultivo.get().id(), tipo.get(),
                obtentor.get(), d.isEmpty() ? null : Integer.valueOf(d));
    }

    /** Problema con lo capturado; vacío si está bien o si aún no se escribe el nombre (no regaña de entrada). */
    private String calcularMensaje() {
        if (nombre.get() == null || nombre.get().isBlank()) {
            return "";
        }
        DatosVariedad d;
        try {
            d = VariedadServicio.validar(capturado());
        } catch (ErrorNegocio e) {
            return e.getMessage();
        } catch (NumberFormatException e) {
            return "Los días a madurez deben ser un número entero.";
        }
        Variedad propia = original.get();
        for (Variedad v : existentes) {
            if (v.idCultivo() == d.idCultivo() && v.nombre().equalsIgnoreCase(d.nombre())
                    && (propia == null || v.id() != propia.id())) {
                return "Ya existe la variedad " + v.nombre() + " en " + v.cultivo() + ".";
            }
        }
        return "";
    }

    /** {@code true} si al guardar cambia el nombre de una variedad existente. */
    public boolean cambiaNombre() {
        Optional<DatosVariedad> d = datos();
        return original.get() != null && d.isPresent() && !original.get().nombre().equals(d.get().nombre());
    }

    public StringProperty nombreProperty() { return nombre; }
    public ObjectProperty<Cultivo> cultivoProperty() { return cultivo; }
    public ObjectProperty<TipoVariedad> tipoProperty() { return tipo; }
    public StringProperty obtentorProperty() { return obtentor; }
    public StringProperty diasProperty() { return dias; }
    public BooleanProperty cultivoBloqueadoProperty() { return cultivoBloqueado; }
    public ObservableList<Variedad> existentes() { return existentes; }
    public ObjectProperty<Variedad> originalProperty() { return original; }
    /** Mensaje de validación para mostrar bajo el formulario. */
    public StringBinding mensajeProperty() { return mensaje; }
    /** Válido y distinto de lo guardado (o nuevo): habilita Guardar. */
    public BooleanBinding cambiadoProperty() { return cambiado; }
}
