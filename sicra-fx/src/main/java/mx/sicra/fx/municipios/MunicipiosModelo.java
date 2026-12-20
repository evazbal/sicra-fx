package mx.sicra.fx.municipios;

import javafx.beans.binding.Bindings;
import javafx.beans.binding.BooleanBinding;
import javafx.beans.binding.StringBinding;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleObjectProperty;
import mx.sicra.core.municipios.Estado;
import mx.sicra.core.municipios.Municipio;

/**
 * Estado de la pantalla de Municipios: el formulario, el municipio seleccionado (sus usos vienen en la lista) y
 * qué se puede hacer. Sin vista ni base de datos: se prueba con JUnit.
 */
public class MunicipiosModelo {

    /** Filtro especial: municipios que aún no tienen estado (anteriores a V237). */
    public static final Estado SIN_ESTADO = new Estado(-1, "Sin estado", "");
    /** Filtro especial: todos. */
    public static final Estado TODOS = new Estado(0, "Todos los estados", "");

    private final FormularioMunicipio formulario = new FormularioMunicipio();
    private final ObjectProperty<Municipio> seleccionado = new SimpleObjectProperty<>(this, "seleccionado");
    private final ObjectProperty<Estado> estadoFiltro = new SimpleObjectProperty<>(this, "estadoFiltro", TODOS);
    private final BooleanProperty ocupado = new SimpleBooleanProperty(this, "ocupado");

    private final BooleanBinding puedeGuardar;
    private final BooleanBinding puedeBorrar;
    private final StringBinding titulo;
    private final StringBinding textoUsos;

    public MunicipiosModelo() {
        puedeGuardar = formulario.cambiadoProperty().and(formulario.mensajeProperty().isEmpty()).and(ocupado.not());
        puedeBorrar = seleccionado.isNotNull().and(ocupado.not());
        titulo = Bindings.createStringBinding(() -> seleccionado.get() == null ? "Nuevo municipio"
                : seleccionado.get().nombreCompleto(), seleccionado);
        textoUsos = Bindings.createStringBinding(() -> {
            Municipio m = seleccionado.get();
            if (m == null) {
                return "";
            }
            String usos = m.usos().enUso() ? "Lo usan " + m.usos().descripcion() + "." : "Sin uso: se puede borrar.";
            return m.idEstado() == null ? "Falta el estado: elíjalo y pulse Guardar. " + usos : usos;
        }, seleccionado);
        seleccionado.addListener((o, antes, m) -> formulario.cargar(m, estadoParaNuevo()));
    }

    /** El estado del filtro, si es uno real; es el propuesto para un municipio nuevo. */
    public Estado estadoParaNuevo() {
        Estado e = estadoFiltro.get();
        return e == null || e.id() <= 0 ? null : e;
    }

    /** ¿El municipio pasa el filtro de estado? */
    public boolean pasaFiltro(Municipio m) {
        Estado e = estadoFiltro.get();
        if (e == null || e.id() == TODOS.id()) {
            return true;
        }
        if (e.id() == SIN_ESTADO.id()) {
            return m.idEstado() == null;
        }
        return m.idEstado() != null && m.idEstado() == e.id();
    }

    public FormularioMunicipio formulario() { return formulario; }
    public ObjectProperty<Municipio> seleccionadoProperty() { return seleccionado; }
    public ObjectProperty<Estado> estadoFiltroProperty() { return estadoFiltro; }
    public BooleanProperty ocupadoProperty() { return ocupado; }
    public BooleanBinding puedeGuardarProperty() { return puedeGuardar; }
    public BooleanBinding puedeBorrarProperty() { return puedeBorrar; }
    public StringBinding tituloProperty() { return titulo; }
    public StringBinding textoUsosProperty() { return textoUsos; }
}
