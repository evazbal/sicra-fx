package mx.sicra.fx.tiposplanta;

import java.util.Locale;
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
import mx.sicra.core.tiposplanta.DatosTipoPlanta;
import mx.sicra.core.tiposplanta.TipoPlanta;
import mx.sicra.core.tiposplanta.TipoPlantaServicio;
import mx.sicra.fx.componentes.FormatosFX;

/**
 * Estado del formulario de un tipo de planta (alta o edición), compartido por el catálogo y por el alta rápida
 * del selector. Valida en vivo con las MISMAS reglas del servicio ({@link TipoPlantaServicio#validar}) más el
 * nombre repetido contra la lista cargada. Solo propiedades de JavaFX: se prueba sin pantalla.
 */
public class FormularioTipoPlanta {

    private final StringProperty nombre = new SimpleStringProperty(this, "nombre", "");
    private final ObjectProperty<Cultivo> cultivo = new SimpleObjectProperty<>(this, "cultivo");
    /** Peso medio en gramos, como se escribe (vacío = no se conoce). */
    private final StringProperty peso = new SimpleStringProperty(this, "peso", "");
    /** El cultivo no se puede cambiar (material en uso por melgas, o selector de un lote). */
    private final BooleanProperty cultivoBloqueado = new SimpleBooleanProperty(this, "cultivoBloqueado");

    /** Tipos existentes, para avisar si el nombre ya existe en el cultivo. */
    private final ObservableList<TipoPlanta> existentes = FXCollections.observableArrayList();
    private final ObjectProperty<TipoPlanta> original = new SimpleObjectProperty<>(this, "original");
    private final ObservableList<Cultivo> catalogo = FXCollections.observableArrayList();

    private final StringBinding mensaje;
    private final BooleanBinding cambiado;

    public FormularioTipoPlanta() {
        mensaje = Bindings.createStringBinding(this::calcularMensaje, nombre, cultivo, peso, existentes, original);
        cambiado = Bindings.createBooleanBinding(() -> {
            Optional<DatosTipoPlanta> d = datos();
            return d.isPresent() && (original.get() == null || !original.get().datos().equals(d.get()));
        }, nombre, cultivo, peso, original);
    }

    /** Carga un tipo para editarlo, o deja el formulario vacío ({@code null}) con el cultivo dado. */
    public void cargar(TipoPlanta t, Cultivo cultivoPorDefecto) {
        original.set(t);
        nombre.set(t == null ? "" : t.nombre());
        peso.set(t == null ? "" : textoPeso(t.pesoMedio()));
        cultivo.set(t == null ? cultivoPorDefecto : buscarCultivo(t.idCultivo(), t.cultivo(), cultivoPorDefecto));
    }

    /** 412.5 → "412.50"; {@code null} → "". */
    static String textoPeso(Double p) {
        return p == null ? "" : String.format(Locale.ROOT, "%.2f", p);
    }

    private Cultivo buscarCultivo(int id, String nombreCultivo, Cultivo respaldo) {
        if (respaldo != null && respaldo.id() == id) {
            return respaldo;
        }
        // Un material antiguo puede ser de un cultivo que ya no está en el combo (inactivo o que dejó de requerir
        // tipo de planta): se muestra igual para no perderlo al guardar.
        return catalogo.stream().filter(c -> c.id() == id).findFirst()
                .orElse(new Cultivo(id, nombreCultivo == null ? "Cultivo " + id : nombreCultivo, true));
    }

    /** Los cultivos del combo (para reconocer el cultivo del material cargado). */
    public ObservableList<Cultivo> catalogo() {
        return catalogo;
    }

    /** Lo capturado, validado y normalizado; vacío si aún no es válido. */
    public Optional<DatosTipoPlanta> datos() {
        try {
            return Optional.of(TipoPlantaServicio.validar(capturado()));
        } catch (ErrorNegocio | NumberFormatException e) {
            return Optional.empty();
        }
    }

    private DatosTipoPlanta capturado() {
        java.math.BigDecimal p = FormatosFX.leerDecimal(peso.get());
        return new DatosTipoPlanta(nombre.get(), cultivo.get() == null ? 0 : cultivo.get().id(),
                p == null ? null : p.doubleValue());
    }

    /** Problema con lo capturado; vacío si está bien o si aún no se escribe el nombre (no regaña de entrada). */
    private String calcularMensaje() {
        if (nombre.get() == null || nombre.get().isBlank()) {
            return "";
        }
        DatosTipoPlanta d;
        try {
            d = TipoPlantaServicio.validar(capturado());
        } catch (ErrorNegocio e) {
            return e.getMessage();
        } catch (NumberFormatException e) {
            return "El peso medio debe ser un número.";
        }
        TipoPlanta propio = original.get();
        for (TipoPlanta t : existentes) {
            if (t.idCultivo() == d.idCultivo() && t.nombre().equalsIgnoreCase(d.nombre())
                    && (propio == null || t.id() != propio.id())) {
                return "Ya existe el material " + t.nombre() + " en " + t.cultivo() + ".";
            }
        }
        return "";
    }

    public StringProperty nombreProperty() { return nombre; }
    public ObjectProperty<Cultivo> cultivoProperty() { return cultivo; }
    public StringProperty pesoProperty() { return peso; }
    public BooleanProperty cultivoBloqueadoProperty() { return cultivoBloqueado; }
    public ObservableList<TipoPlanta> existentes() { return existentes; }
    public ObjectProperty<TipoPlanta> originalProperty() { return original; }
    /** Mensaje de validación para mostrar bajo el formulario. */
    public StringBinding mensajeProperty() { return mensaje; }
    /** Válido y distinto de lo guardado (o nuevo): habilita Guardar. */
    public BooleanBinding cambiadoProperty() { return cambiado; }
}
