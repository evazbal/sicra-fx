package mx.sicra.fx.maquinaria;

import java.time.LocalDate;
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
import mx.sicra.core.maquinaria.DatosEquipo;
import mx.sicra.core.maquinaria.Equipo;
import mx.sicra.core.maquinaria.EstatusEquipo;
import mx.sicra.core.maquinaria.MaquinariaServicio;
import mx.sicra.core.maquinaria.TipoEquipo;
import mx.sicra.core.maquinaria.UnidadUso;
import mx.sicra.core.servicio.ErrorNegocio;

/**
 * Estado del formulario de un equipo (alta o edición). Valida en vivo con las MISMAS reglas del servicio
 * ({@link MaquinariaServicio#validar(DatosEquipo, LocalDate)}) más el No. económico repetido contra la lista cargada.
 * Solo propiedades de JavaFX: se prueba sin pantalla.
 */
public class FormularioEquipo {

    private final StringProperty noEconomico = new SimpleStringProperty(this, "noEconomico", "");
    private final ObjectProperty<TipoEquipo> tipo = new SimpleObjectProperty<>(this, "tipo", TipoEquipo.TRACTOR);
    private final ObjectProperty<UnidadUso> unidad = new SimpleObjectProperty<>(this, "unidad", UnidadUso.HORAS);
    private final ObjectProperty<EstatusEquipo> estatus = new SimpleObjectProperty<>(this, "estatus",
            EstatusEquipo.ACTIVO);
    private final StringProperty marca = new SimpleStringProperty(this, "marca", "");
    private final StringProperty modelo = new SimpleStringProperty(this, "modelo", "");
    private final StringProperty anio = new SimpleStringProperty(this, "anio", "");
    private final ObjectProperty<LocalDate> adquisicion = new SimpleObjectProperty<>(this, "adquisicion");
    private final StringProperty valor = new SimpleStringProperty(this, "valor", "");
    private final StringProperty vidaUtil = new SimpleStringProperty(this, "vidaUtil", "");
    private final StringProperty observaciones = new SimpleStringProperty(this, "observaciones", "");

    private final ObservableList<Equipo> existentes = FXCollections.observableArrayList();
    private final ObjectProperty<Equipo> original = new SimpleObjectProperty<>(this, "original");
    private final StringBinding mensaje;
    private final BooleanBinding cambiado;
    private final BooleanBinding unidadFija;
    private boolean cargando;

    public FormularioEquipo() {
        mensaje = Bindings.createStringBinding(this::calcularMensaje, noEconomico, tipo, unidad, estatus, marca,
                modelo, anio, adquisicion, valor, vidaUtil, observaciones, existentes, original);
        cambiado = Bindings.createBooleanBinding(() -> {
            Optional<DatosEquipo> d = datos();
            return d.isPresent() && (original.get() == null || !original.get().datos().equals(d.get()));
        }, noEconomico, tipo, unidad, estatus, marca, modelo, anio, adquisicion, valor, vidaUtil, observaciones,
                original);
        unidadFija = Bindings.createBooleanBinding(() -> original.get() != null && original.get().unidadFija(),
                original);
        // Al elegir el tipo se sugiere su unidad (implemento → sin medidor), salvo que la unidad ya sea fija.
        tipo.addListener((o, antes, t) -> {
            if (!cargando && t != null && !unidadFija.get()) {
                unidad.set(t.unidadSugerida());
            }
        });
    }

    /** Carga un equipo para editarlo, o deja el formulario vacío ({@code null}). */
    public void cargar(Equipo e) {
        cargando = true;
        try {
            original.set(e);
            DatosEquipo d = e == null ? null : e.datos();
            noEconomico.set(d == null ? "" : d.noEconomico());
            tipo.set(d == null ? TipoEquipo.TRACTOR : d.tipo());
            unidad.set(d == null ? UnidadUso.HORAS : d.unidad());
            estatus.set(d == null ? EstatusEquipo.ACTIVO : d.estatus());
            marca.set(d == null ? "" : d.marca());
            modelo.set(d == null ? "" : d.modelo());
            anio.set(d == null || d.anio() == null ? "" : String.valueOf(d.anio()));
            adquisicion.set(d == null ? null : d.fechaAdquisicion());
            valor.set(d == null || d.valorAdquisicion() == null ? "" : texto(d.valorAdquisicion()));
            vidaUtil.set(d == null || d.vidaUtilAnios() == null ? "" : String.valueOf(d.vidaUtilAnios()));
            observaciones.set(d == null ? "" : d.observaciones());
        } finally {
            cargando = false;
        }
    }

    /** 980000.0 → «980000.00» (como lo deja el campo con dos decimales). */
    static String texto(double v) {
        return new java.math.BigDecimal(v).setScale(2, java.math.RoundingMode.HALF_UP).toPlainString();
    }

    /** Lo capturado, validado y normalizado; vacío si aún no es válido. */
    public Optional<DatosEquipo> datos() {
        try {
            return Optional.of(MaquinariaServicio.validar(capturado(), LocalDate.now()));
        } catch (ErrorNegocio | NumberFormatException e) {
            return Optional.empty();
        }
    }

    private DatosEquipo capturado() {
        return new DatosEquipo(noEconomico.get(), tipo.get(), marca.get(), modelo.get(), entero(anio.get()),
                unidad.get(), estatus.get(), adquisicion.get(), decimal(valor.get()), entero(vidaUtil.get()),
                observaciones.get());
    }

    private static Integer entero(String s) {
        return s == null || s.isBlank() ? null : Integer.valueOf(s.trim());
    }

    private static Double decimal(String s) {
        return s == null || s.isBlank() ? null : Double.valueOf(s.trim().replace(",", ""));
    }

    /** Problema con lo capturado; vacío si está bien o si aún no se escribe el No. económico. */
    private String calcularMensaje() {
        if (noEconomico.get() == null || noEconomico.get().isBlank()) {
            return "";
        }
        DatosEquipo d;
        try {
            d = MaquinariaServicio.validar(capturado(), LocalDate.now());
        } catch (ErrorNegocio e) {
            return e.getMessage();
        } catch (NumberFormatException e) {
            return "Revise los números capturados.";
        }
        Equipo propio = original.get();
        for (Equipo e : existentes) {
            if (e.noEconomico().equalsIgnoreCase(d.noEconomico()) && (propio == null || e.id() != propio.id())) {
                return "Ya existe el equipo " + e.etiqueta() + " con ese No. económico"
                        + (e.deBaja() ? " (dado de baja: puede reactivarlo)." : ".");
            }
        }
        return "";
    }

    public StringProperty noEconomicoProperty() { return noEconomico; }
    public ObjectProperty<TipoEquipo> tipoProperty() { return tipo; }
    public ObjectProperty<UnidadUso> unidadProperty() { return unidad; }
    public ObjectProperty<EstatusEquipo> estatusProperty() { return estatus; }
    public StringProperty marcaProperty() { return marca; }
    public StringProperty modeloProperty() { return modelo; }
    public StringProperty anioProperty() { return anio; }
    public ObjectProperty<LocalDate> adquisicionProperty() { return adquisicion; }
    public StringProperty valorProperty() { return valor; }
    public StringProperty vidaUtilProperty() { return vidaUtil; }
    public StringProperty observacionesProperty() { return observaciones; }
    public ObservableList<Equipo> existentes() { return existentes; }
    public ObjectProperty<Equipo> originalProperty() { return original; }
    public StringBinding mensajeProperty() { return mensaje; }
    /** Válido y distinto de lo guardado (o nuevo): habilita Guardar. */
    public BooleanBinding cambiadoProperty() { return cambiado; }
    /** La unidad no se puede cambiar (el equipo tiene lecturas o planes por uso). */
    public BooleanBinding unidadFijaProperty() { return unidadFija; }
}
