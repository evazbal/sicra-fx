package mx.sicra.fx.cultivos;

import java.math.BigDecimal;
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
import mx.sicra.core.cultivos.CultivosServicio;
import mx.sicra.core.cultivos.DatosCultivo;
import mx.sicra.core.cultivos.FichaCultivo;
import mx.sicra.core.cultivos.GrupoCultivo;
import mx.sicra.core.cultivos.ReferenciaCE;
import mx.sicra.core.servicio.ErrorNegocio;
import mx.sicra.fx.componentes.FormatosFX;

/**
 * Estado del formulario de un cultivo (pestañas Datos y Referencia CE). Valida en vivo con las MISMAS reglas
 * del servicio ({@link CultivosServicio#validar}) y avisa si el nombre ya es de otro cultivo ({@link #existentes()}).
 * El grupo solo se elige al crear. Sin pantalla: se prueba con JUnit.
 */
public class FormularioCultivo {

    private final StringProperty nombre = new SimpleStringProperty(this, "nombre", "");
    private final StringProperty cientifico = new SimpleStringProperty(this, "cientifico", "");
    private final ObjectProperty<GrupoCultivo> grupo = new SimpleObjectProperty<>(this, "grupo");
    private final BooleanProperty requiereTipoPlanta = new SimpleBooleanProperty(this, "requiereTipoPlanta");
    private final StringProperty foliarMin = new SimpleStringProperty(this, "foliarMin", "");
    private final StringProperty foliarMax = new SimpleStringProperty(this, "foliarMax", "");
    private final StringProperty foliarMaxima = new SimpleStringProperty(this, "foliarMaxima", "");
    private final StringProperty sueloMin = new SimpleStringProperty(this, "sueloMin", "");
    private final StringProperty sueloMax = new SimpleStringProperty(this, "sueloMax", "");
    private final StringProperty sueloMaxima = new SimpleStringProperty(this, "sueloMaxima", "");
    private final StringProperty mitigantes = new SimpleStringProperty(this, "mitigantes", "");
    private final StringProperty notas = new SimpleStringProperty(this, "notas", "");
    private final StringProperty via = new SimpleStringProperty(this, "via", "");
    private final StringProperty concentracion = new SimpleStringProperty(this, "concentracion", "");
    private final ObjectProperty<FichaCultivo> original = new SimpleObjectProperty<>(this, "original");
    private final ObservableList<GrupoCultivo> grupos = FXCollections.observableArrayList();
    private final ObservableList<FichaCultivo> existentes = FXCollections.observableArrayList();

    private final StringBinding mensaje;
    private final BooleanBinding cambiado;
    private final BooleanBinding grupoEditable;
    private final StringBinding propiedadesGrupo;

    public FormularioCultivo() {
        Observable[] todo = {nombre, cientifico, grupo, requiereTipoPlanta, foliarMin, foliarMax, foliarMaxima,
            sueloMin, sueloMax, sueloMaxima, mitigantes, notas, via, concentracion, original, existentes};
        mensaje = Bindings.createStringBinding(this::calcularMensaje, todo);
        cambiado = Bindings.createBooleanBinding(() -> {
            Optional<DatosCultivo> d = datos();
            return d.isPresent() && (original.get() == null || !normalizado(original.get().datos()).equals(d.get()));
        }, todo);
        grupoEditable = original.isNull();
        propiedadesGrupo = Bindings.createStringBinding(() -> grupo.get() == null ? "" : grupo.get().propiedades(), grupo);
    }

    /** Carga un cultivo para editarlo, o deja el formulario vacío ({@code null}). */
    public void cargar(FichaCultivo f) {
        original.set(f);
        DatosCultivo d = f == null ? null : f.datos();
        ReferenciaCE ce = d == null ? ReferenciaCE.VACIA : d.ce();
        nombre.set(d == null ? "" : d.nombre());
        cientifico.set(d == null || d.nombreCientifico() == null ? "" : d.nombreCientifico());
        grupo.set(d == null ? null : grupos.stream().filter(g -> g.id() == d.idGrupo()).findFirst().orElse(f.grupo()));
        requiereTipoPlanta.set(d != null && d.requiereTipoPlanta());
        foliarMin.set(texto(ce.foliarMin()));
        foliarMax.set(texto(ce.foliarMax()));
        foliarMaxima.set(texto(ce.foliarMaxima()));
        sueloMin.set(texto(ce.sueloMin()));
        sueloMax.set(texto(ce.sueloMax()));
        sueloMaxima.set(texto(ce.sueloMaxima()));
        mitigantes.set(nulo(ce.mitigantes()));
        notas.set(nulo(ce.notas()));
        via.set(nulo(ce.via()));
        concentracion.set(nulo(ce.concentracion()));
    }

    private static String texto(BigDecimal v) {
        return v == null ? "" : v.stripTrailingZeros().toPlainString();
    }

    private static String nulo(String s) {
        return s == null ? "" : s;
    }

    /** Lo capturado, validado y normalizado; vacío si aún no es válido o el nombre se repite. */
    public Optional<DatosCultivo> datos() {
        try {
            DatosCultivo d = CultivosServicio.validar(capturado());
            return repetido(d).isEmpty() ? Optional.of(d) : Optional.empty();
        } catch (ErrorNegocio | NumberFormatException e) {
            return Optional.empty();
        }
    }

    private DatosCultivo capturado() {
        return new DatosCultivo(nombre.get(), cientifico.get(), grupo.get() == null ? 0 : grupo.get().id(),
                requiereTipoPlanta.get(), new ReferenciaCE(
                        FormatosFX.leerDecimal(foliarMin.get()), FormatosFX.leerDecimal(foliarMax.get()),
                        FormatosFX.leerDecimal(foliarMaxima.get()), FormatosFX.leerDecimal(sueloMin.get()),
                        FormatosFX.leerDecimal(sueloMax.get()), FormatosFX.leerDecimal(sueloMaxima.get()),
                        mitigantes.get(), notas.get(), via.get(), concentracion.get()));
    }

    private String repetido(DatosCultivo d) {
        int propio = original.get() == null ? 0 : original.get().id();
        return existentes.stream().filter(o -> o.id() != propio && o.nombre().equalsIgnoreCase(d.nombre())).findFirst()
                .map(o -> "Ya existe el cultivo " + o.nombre() + (o.activo() ? "." : " (dado de baja: puede reactivarlo)."))
                .orElse("");
    }

    private static DatosCultivo normalizado(DatosCultivo d) {
        try {
            return CultivosServicio.validar(d);
        } catch (ErrorNegocio e) {
            return d;
        }
    }

    /** Problema con lo capturado; vacío si está bien o si aún no se escribe el nombre. */
    private String calcularMensaje() {
        if (nombre.get() == null || nombre.get().isBlank()) {
            return "";
        }
        try {
            return repetido(CultivosServicio.validar(capturado()));
        } catch (ErrorNegocio e) {
            return e.getMessage();
        } catch (NumberFormatException e) {
            return "Revise los valores de CE: deben ser números.";
        }
    }

    public StringProperty nombreProperty() { return nombre; }
    public StringProperty cientificoProperty() { return cientifico; }
    public ObjectProperty<GrupoCultivo> grupoProperty() { return grupo; }
    public BooleanProperty requiereTipoPlantaProperty() { return requiereTipoPlanta; }
    public StringProperty foliarMinProperty() { return foliarMin; }
    public StringProperty foliarMaxProperty() { return foliarMax; }
    public StringProperty foliarMaximaProperty() { return foliarMaxima; }
    public StringProperty sueloMinProperty() { return sueloMin; }
    public StringProperty sueloMaxProperty() { return sueloMax; }
    public StringProperty sueloMaximaProperty() { return sueloMaxima; }
    public StringProperty mitigantesProperty() { return mitigantes; }
    public StringProperty notasProperty() { return notas; }
    public StringProperty viaProperty() { return via; }
    public StringProperty concentracionProperty() { return concentracion; }
    public ObjectProperty<FichaCultivo> originalProperty() { return original; }
    public ObservableList<GrupoCultivo> grupos() { return grupos; }
    public ObservableList<FichaCultivo> existentes() { return existentes; }
    public StringBinding mensajeProperty() { return mensaje; }
    public BooleanBinding cambiadoProperty() { return cambiado; }
    /** El grupo se elige solo al crear. */
    public BooleanBinding grupoEditableProperty() { return grupoEditable; }
    public StringBinding propiedadesGrupoProperty() { return propiedadesGrupo; }
}
