package mx.sicra.fx.tiposplanta;

import javafx.beans.binding.Bindings;
import javafx.beans.binding.BooleanBinding;
import javafx.beans.binding.StringBinding;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleObjectProperty;
import mx.sicra.core.cultivos.Cultivo;
import mx.sicra.core.tiposplanta.TipoPlanta;
import mx.sicra.core.tiposplanta.TipoPlantaServicio;

/**
 * Estado de la pantalla de Tipos de planta: el formulario, el material seleccionado, cuántas melgas lo usan y
 * qué se puede hacer. Sin vista ni base de datos: se prueba con JUnit.
 */
public class TiposPlantaModelo {

    private final FormularioTipoPlanta formulario = new FormularioTipoPlanta();
    private final ObjectProperty<TipoPlanta> seleccionado = new SimpleObjectProperty<>(this, "seleccionado");
    /** Melgas que usan el seleccionado; {@code null} mientras se consulta. */
    private final ObjectProperty<Integer> melgas = new SimpleObjectProperty<>(this, "melgas");
    private final ObjectProperty<Cultivo> cultivoFiltro = new SimpleObjectProperty<>(this, "cultivoFiltro");
    private final BooleanProperty ocupado = new SimpleBooleanProperty(this, "ocupado");

    private final BooleanBinding puedeGuardar;
    private final BooleanBinding puedeBorrar;
    private final StringBinding titulo;
    private final StringBinding motivoCultivoFijo;

    public TiposPlantaModelo() {
        puedeGuardar = formulario.cambiadoProperty().and(formulario.mensajeProperty().isEmpty()).and(ocupado.not());
        puedeBorrar = seleccionado.isNotNull().and(ocupado.not());
        titulo = Bindings.createStringBinding(() -> seleccionado.get() == null ? "Nuevo material de siembra"
                : seleccionado.get().nombre(), seleccionado);
        // Al editar, el cultivo se bloquea mientras no se sepa cuántas melgas lo usan, y queda fijo si alguna lo usa.
        formulario.cultivoBloqueadoProperty().bind(Bindings.createBooleanBinding(
                () -> seleccionado.get() != null && (melgas.get() == null || melgas.get() > 0),
                seleccionado, melgas));
        motivoCultivoFijo = Bindings.createStringBinding(() -> seleccionado.get() != null && melgas.get() != null
                && melgas.get() > 0 ? "Fijo: lo usan " + TipoPlantaServicio.textoMelgas(melgas.get()) + "." : "",
                seleccionado, melgas);
        seleccionado.addListener((o, antes, t) -> {
            melgas.set(null);
            formulario.cargar(t, cultivoFiltro.get());
        });
    }

    /** Texto de uso del material seleccionado. */
    public String textoUsos() {
        if (seleccionado.get() == null) {
            return "";
        }
        Integer n = melgas.get();
        if (n == null) {
            return "Consultando dónde se usa…";
        }
        return n > 0 ? "Lo usan " + TipoPlantaServicio.textoMelgas(n) + "." : "Sin uso: se puede borrar.";
    }

    public FormularioTipoPlanta formulario() { return formulario; }
    public ObjectProperty<TipoPlanta> seleccionadoProperty() { return seleccionado; }
    public ObjectProperty<Integer> melgasProperty() { return melgas; }
    /** Cultivo del filtro ({@code null} = todos); es el cultivo propuesto para un material nuevo. */
    public ObjectProperty<Cultivo> cultivoFiltroProperty() { return cultivoFiltro; }
    public BooleanProperty ocupadoProperty() { return ocupado; }
    public BooleanBinding puedeGuardarProperty() { return puedeGuardar; }
    public BooleanBinding puedeBorrarProperty() { return puedeBorrar; }
    public StringBinding tituloProperty() { return titulo; }
    public StringBinding motivoCultivoFijoProperty() { return motivoCultivoFijo; }
}
