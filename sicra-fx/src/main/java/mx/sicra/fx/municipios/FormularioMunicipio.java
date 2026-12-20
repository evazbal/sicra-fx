package mx.sicra.fx.municipios;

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
import mx.sicra.core.municipios.DatosMunicipio;
import mx.sicra.core.municipios.Estado;
import mx.sicra.core.municipios.Municipio;
import mx.sicra.core.municipios.MunicipioServicio;
import mx.sicra.core.servicio.ErrorNegocio;

/**
 * Estado del formulario de un municipio (alta o edición), compartido por el catálogo y por el alta rápida del
 * selector. Valida en vivo con las MISMAS reglas del servicio ({@link MunicipioServicio#validar}) más el nombre
 * repetido en el estado contra la lista cargada. Solo propiedades de JavaFX: se prueba sin pantalla.
 */
public class FormularioMunicipio {

    private final StringProperty nombre = new SimpleStringProperty(this, "nombre", "");
    private final ObjectProperty<Estado> estado = new SimpleObjectProperty<>(this, "estado");

    /** Municipios existentes, para avisar si el nombre ya existe en el estado. */
    private final ObservableList<Municipio> existentes = FXCollections.observableArrayList();
    private final ObservableList<Estado> estados = FXCollections.observableArrayList();
    private final ObjectProperty<Municipio> original = new SimpleObjectProperty<>(this, "original");

    private final StringBinding mensaje;
    private final BooleanBinding cambiado;

    public FormularioMunicipio() {
        mensaje = Bindings.createStringBinding(this::calcularMensaje, nombre, estado, existentes, original);
        cambiado = Bindings.createBooleanBinding(() -> {
            Optional<DatosMunicipio> d = datos();
            return d.isPresent() && (original.get() == null || !original.get().datos().equals(d.get()));
        }, nombre, estado, original);
    }

    /** Carga un municipio para editarlo, o deja el formulario vacío ({@code null}) con el estado dado. */
    public void cargar(Municipio m, Estado estadoPorDefecto) {
        original.set(m);
        nombre.set(m == null ? "" : m.nombre());
        estado.set(m == null ? estadoPorDefecto
                : m.idEstado() == null ? null
                : estados.stream().filter(e -> e.id() == m.idEstado()).findFirst()
                        .orElse(new Estado(m.idEstado(), m.estado(), m.abreviatura())));
    }

    /** Los 32 estados (los del combo). */
    public ObservableList<Estado> estados() {
        return estados;
    }

    /** Lo capturado, validado y normalizado; vacío si aún no es válido. */
    public Optional<DatosMunicipio> datos() {
        try {
            return Optional.of(MunicipioServicio.validar(capturado()));
        } catch (ErrorNegocio e) {
            return Optional.empty();
        }
    }

    private DatosMunicipio capturado() {
        return new DatosMunicipio(nombre.get(), estado.get() == null ? 0 : estado.get().id());
    }

    /** Problema con lo capturado; vacío si está bien o si aún no se escribe el nombre (no regaña de entrada). */
    private String calcularMensaje() {
        if (nombre.get() == null || nombre.get().isBlank()) {
            return "";
        }
        DatosMunicipio d;
        try {
            d = MunicipioServicio.validar(capturado());
        } catch (ErrorNegocio e) {
            return e.getMessage();
        }
        String buscado = Textos.sinAcentos(d.nombre());
        Municipio propio = original.get();
        for (Municipio m : existentes) {
            if (m.idEstado() != null && m.idEstado() == d.idEstado() && Textos.sinAcentos(m.nombre()).equals(buscado)
                    && (propio == null || m.id() != propio.id())) {
                return "Ya existe el municipio " + m.nombre() + " en " + m.estado() + ".";
            }
        }
        return "";
    }

    public StringProperty nombreProperty() { return nombre; }
    public ObjectProperty<Estado> estadoProperty() { return estado; }
    public ObservableList<Municipio> existentes() { return existentes; }
    public ObjectProperty<Municipio> originalProperty() { return original; }
    /** Mensaje de validación para mostrar bajo el formulario. */
    public StringBinding mensajeProperty() { return mensaje; }
    /** Válido y distinto de lo guardado (o nuevo): habilita Guardar. */
    public BooleanBinding cambiadoProperty() { return cambiado; }

    /** Comparación como la columna (utf8mb4_general_ci): sin mayúsculas ni acentos. */
    static final class Textos {
        private Textos() {
        }

        static String sinAcentos(String s) {
            return java.text.Normalizer.normalize(s == null ? "" : s, java.text.Normalizer.Form.NFD)
                    .replaceAll("\\p{M}", "").toUpperCase(java.util.Locale.ROOT);
        }
    }
}
