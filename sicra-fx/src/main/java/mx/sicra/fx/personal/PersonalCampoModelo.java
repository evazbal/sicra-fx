package mx.sicra.fx.personal;

import java.time.format.DateTimeFormatter;
import javafx.beans.binding.Bindings;
import javafx.beans.binding.BooleanBinding;
import javafx.beans.binding.StringBinding;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleObjectProperty;
import mx.sicra.core.personal.FichaEmpleado;
import mx.sicra.core.personal.ResumenGrupo;

/**
 * Estado de la pantalla Personal de Campo: formulario, empleado seleccionado, filtros (activos/bajas, grupo) y
 * qué se puede hacer. Sin vista ni base de datos: se prueba con JUnit.
 */
public class PersonalCampoModelo {

    /** Filtro por estado del empleado. */
    public enum FiltroEstado {
        ACTIVOS("Activos"), BAJAS("De baja"), TODOS("Activos y de baja");

        private final String texto;

        FiltroEstado(String texto) {
            this.texto = texto;
        }

        @Override
        public String toString() {
            return texto;
        }
    }

    /** Filtro especial: todos los grupos. */
    public static final ResumenGrupo TODOS_LOS_GRUPOS = new ResumenGrupo(0, "Todos los grupos", 0, 0);

    static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final FormularioEmpleado formulario = new FormularioEmpleado();
    private final ObjectProperty<FichaEmpleado> seleccionado = new SimpleObjectProperty<>(this, "seleccionado");
    private final ObjectProperty<FiltroEstado> filtroEstado = new SimpleObjectProperty<>(this, "filtroEstado", FiltroEstado.ACTIVOS);
    private final ObjectProperty<ResumenGrupo> filtroGrupo = new SimpleObjectProperty<>(this, "filtroGrupo", TODOS_LOS_GRUPOS);
    private final BooleanProperty ocupado = new SimpleBooleanProperty(this, "ocupado");

    private final BooleanBinding puedeGuardar;
    private final BooleanBinding puedeEliminar;
    private final BooleanBinding puedeCambiarEstado;
    private final StringBinding textoCambiarEstado;
    private final StringBinding titulo;
    private final StringBinding textoHistorial;

    public PersonalCampoModelo() {
        puedeGuardar = formulario.cambiadoProperty().and(formulario.mensajeProperty().isEmpty()).and(ocupado.not());
        puedeEliminar = Bindings.createBooleanBinding(() -> seleccionado.get() != null
                && seleccionado.get().participaciones() == 0 && !ocupado.get(), seleccionado, ocupado);
        puedeCambiarEstado = seleccionado.isNotNull().and(ocupado.not());
        textoCambiarEstado = Bindings.createStringBinding(() -> seleccionado.get() != null && !seleccionado.get().activo()
                ? "Reactivar" : "Dar de baja", seleccionado);
        titulo = Bindings.createStringBinding(() -> {
            FichaEmpleado f = seleccionado.get();
            return f == null ? "Nueva persona" : f.nombre() + "  ·  ID " + f.id() + (f.activo() ? "" : "  (de baja)");
        }, seleccionado);
        textoHistorial = Bindings.createStringBinding(() -> historial(seleccionado.get()), seleccionado);
        seleccionado.addListener((o, antes, f) -> formulario.cargar(f, grupoParaNueva()));
    }

    /** «Participó 120 veces; la última el 12/03/2025.» y, si está de baja, qué significa. */
    static String historial(FichaEmpleado f) {
        if (f == null) {
            return "";
        }
        String h;
        if (f.participaciones() == 0) {
            h = "Nunca ha participado en actividades: se puede eliminar.";
        } else {
            h = "Participó " + f.participaciones() + (f.participaciones() == 1 ? " vez" : " veces")
                    + (f.ultimaParticipacion() == null ? "." : "; la última el " + FECHA.format(f.ultimaParticipacion()) + ".")
                    + " No se puede eliminar: si ya no trabaja, dele de baja.";
        }
        return f.activo() ? h : "De baja: no aparece al seleccionar personal y conserva su historial. " + h;
    }

    /** El grupo del filtro, si es uno real: el propuesto para una persona nueva. */
    public ResumenGrupo grupoParaNueva() {
        ResumenGrupo g = filtroGrupo.get();
        if (g == null || g.id() <= 0) {
            return null;
        }
        return formulario.grupos().stream().filter(x -> x.id() == g.id()).findFirst().orElse(g);
    }

    /** ¿Pasa los filtros de estado y grupo? */
    public boolean pasaFiltro(FichaEmpleado f) {
        FiltroEstado e = filtroEstado.get();
        if (e == FiltroEstado.ACTIVOS && !f.activo() || e == FiltroEstado.BAJAS && f.activo()) {
            return false;
        }
        ResumenGrupo g = filtroGrupo.get();
        return g == null || g.id() <= 0 || g.id() == f.idGrupo();
    }

    public FormularioEmpleado formulario() { return formulario; }
    public ObjectProperty<FichaEmpleado> seleccionadoProperty() { return seleccionado; }
    public ObjectProperty<FiltroEstado> filtroEstadoProperty() { return filtroEstado; }
    public ObjectProperty<ResumenGrupo> filtroGrupoProperty() { return filtroGrupo; }
    public BooleanProperty ocupadoProperty() { return ocupado; }
    public BooleanBinding puedeGuardarProperty() { return puedeGuardar; }
    public BooleanBinding puedeEliminarProperty() { return puedeEliminar; }
    public BooleanBinding puedeCambiarEstadoProperty() { return puedeCambiarEstado; }
    public StringBinding textoCambiarEstadoProperty() { return textoCambiarEstado; }
    public StringBinding tituloProperty() { return titulo; }
    public StringBinding textoHistorialProperty() { return textoHistorial; }
}
