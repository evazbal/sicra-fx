package mx.sicra.fx.maquinaria;

import java.time.LocalDate;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;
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
import mx.sicra.core.maquinaria.DatosPlan;
import mx.sicra.core.maquinaria.Equipo;
import mx.sicra.core.maquinaria.PlanMtto;
import mx.sicra.core.maquinaria.RevisionLectura;
import mx.sicra.core.maquinaria.SerieLecturas;
import mx.sicra.core.maquinaria.ServicioMtto;

/**
 * Plan de un servicio para el equipo elegido (alta o edición), con las reglas en vivo: criterio, un plan por
 * servicio, fecha base no futura y obligatoria mientras el servicio no tenga mantenimientos, lectura base que cuadre
 * con las lecturas del equipo. El servicio vuelve a validar todo al guardar.
 */
public class FormularioPlan {

    private final ObjectProperty<Equipo> equipo = new SimpleObjectProperty<>(this, "equipo");
    private final ObjectProperty<SerieLecturas> serie = new SimpleObjectProperty<>(this, "serie", SerieLecturas.vacia());
    private final ObservableList<PlanMtto> existentes = FXCollections.observableArrayList();
    private final ObjectProperty<PlanMtto> original = new SimpleObjectProperty<>(this, "original");
    private final ObjectProperty<ServicioMtto> servicio = new SimpleObjectProperty<>(this, "servicio");
    private final FormularioCriterio criterio = new FormularioCriterio();
    private final ObjectProperty<LocalDate> fechaBase = new SimpleObjectProperty<>(this, "fechaBase");
    private final StringProperty lecturaBase = new SimpleStringProperty(this, "lecturaBase", "");
    private final BooleanProperty activo = new SimpleBooleanProperty(this, "activo", true);
    private final Supplier<LocalDate> hoy;
    private final StringBinding mensaje;
    private final BooleanBinding cambiado;

    public FormularioPlan() {
        this(LocalDate::now);
    }

    FormularioPlan(Supplier<LocalDate> hoy) {
        this.hoy = hoy;
        criterio.conMedidorProperty().bind(Bindings.createObjectBinding(() -> equipo.get() == null ? null
                : equipo.get().datos().unidad().llevaLecturas(), equipo));
        mensaje = Bindings.createStringBinding(this::calcularMensaje, equipo, serie, existentes, original, servicio,
                criterio.mensajeProperty(), criterio.usoProperty(), criterio.mesesProperty(), fechaBase, lecturaBase);
        cambiado = Bindings.createBooleanBinding(() -> {
            Optional<DatosPlan> d = datos();
            return d.isPresent() && (original.get() == null || !original.get().datos().equals(d.get()));
        }, servicio, criterio.usoProperty(), criterio.mesesProperty(), criterio.margenUsoProperty(),
                criterio.margenDiasProperty(), fechaBase, lecturaBase, activo, original, equipo);
    }

    /** Carga un plan para editarlo, o deja un alta en blanco con la fecha base de hoy ({@code null}). */
    public void cargar(PlanMtto p, ServicioMtto delPlan) {
        original.set(p);
        servicio.set(delPlan);
        criterio.cargar(p == null ? null : p.criterio());
        fechaBase.set(p == null ? hoy.get() : p.datos().fechaBase());
        lecturaBase.set(p == null || p.datos().lecturaBase() == null ? ""
                : FormularioEquipo.texto(p.datos().lecturaBase()));
        activo.set(p == null || p.datos().activo());
    }

    private Double lectura() {
        String s = lecturaBase.get();
        return s == null || s.isBlank() ? null : Double.valueOf(s.trim().replace(",", ""));
    }

    private boolean conMedidor() {
        return equipo.get() != null && equipo.get().datos().unidad().llevaLecturas();
    }

    private String calcularMensaje() {
        Equipo e = equipo.get();
        if (e == null || criterio.vacio() && servicio.get() == null) {
            return "";
        }
        if (servicio.get() == null) {
            return "Elija el servicio.";
        }
        PlanMtto propio = original.get();
        for (PlanMtto p : existentes) {
            if (p.datos().idServicio() == servicio.get().id() && (propio == null || p.id() != propio.id())) {
                return "El equipo ya tiene un plan para «" + p.servicio() + "»: selecciónelo en la tabla.";
            }
        }
        if (!criterio.mensajeProperty().get().isEmpty()) {
            return criterio.mensajeProperty().get();
        }
        if (criterio.vacio()) {
            return "Defina cada cuánto vence: horas/km, meses, o los dos.";
        }
        LocalDate f = fechaBase.get();
        if (f != null && f.isAfter(hoy.get())) {
            return "La fecha base no puede ser futura.";
        }
        boolean sinHistoria = propio == null || propio.mantenimientos() == 0;
        if (sinHistoria && f == null) {
            return "Capture la fecha base: desde cuándo se cuenta mientras no haya un servicio registrado.";
        }
        Double l;
        try {
            l = conMedidor() ? lectura() : null;
        } catch (NumberFormatException ex) {
            return "Revise la lectura base.";
        }
        boolean porUso = !criterio.usoProperty().get().isBlank();
        if (sinHistoria && porUso && l == null) {
            return "Capture la lectura base del " + e.datos().unidad().etiqueta().toLowerCase() + " en esa fecha.";
        }
        if (l != null && f != null) {
            RevisionLectura r = serie.get().revisar(f, l, e.datos().unidad(), hoy.get());
            if (!r.valida()) {
                return "Lectura base: " + r.error();
            }
        }
        return "";
    }

    /** Lo capturado listo para guardar; vacío si aún no es válido. */
    public Optional<DatosPlan> datos() {
        if (servicio.get() == null || !Objects.equals(calcularMensaje(), "")) {
            return Optional.empty();
        }
        Optional<mx.sicra.core.maquinaria.CriterioMtto> c = criterio.criterio();
        if (c.isEmpty()) {
            return Optional.empty();
        }
        Double l = conMedidor() ? lectura() : null;
        return Optional.of(new DatosPlan(servicio.get().id(), c.get(), fechaBase.get(),
                l == null ? null : SerieLecturas.redondear(l), activo.get()));
    }

    public ObjectProperty<Equipo> equipoProperty() { return equipo; }
    public ObjectProperty<SerieLecturas> serieProperty() { return serie; }
    public ObservableList<PlanMtto> existentes() { return existentes; }
    public ObjectProperty<PlanMtto> originalProperty() { return original; }
    public ObjectProperty<ServicioMtto> servicioProperty() { return servicio; }
    public FormularioCriterio criterio() { return criterio; }
    public ObjectProperty<LocalDate> fechaBaseProperty() { return fechaBase; }
    public StringProperty lecturaBaseProperty() { return lecturaBase; }
    public BooleanProperty activoProperty() { return activo; }
    public StringBinding mensajeProperty() { return mensaje; }
    public BooleanBinding cambiadoProperty() { return cambiado; }
}
