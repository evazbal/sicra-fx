package mx.sicra.fx.variedades;

import javafx.beans.binding.Bindings;
import javafx.beans.binding.BooleanBinding;
import javafx.beans.binding.StringBinding;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleObjectProperty;
import mx.sicra.core.cultivos.Cultivo;
import mx.sicra.core.variedades.UsosVariedad;
import mx.sicra.core.variedades.Variedad;

/**
 * Estado de la pantalla de Variedades: el formulario, la variedad seleccionada, quién la usa y qué se puede
 * hacer. Sin vista ni base de datos: se prueba con JUnit.
 */
public class VariedadesModelo {

    private final FormularioVariedad formulario = new FormularioVariedad();
    private final ObjectProperty<Variedad> seleccionado = new SimpleObjectProperty<>(this, "seleccionado");
    private final ObjectProperty<UsosVariedad> usos = new SimpleObjectProperty<>(this, "usos");
    private final ObjectProperty<Cultivo> cultivoFiltro = new SimpleObjectProperty<>(this, "cultivoFiltro");
    private final BooleanProperty ocupado = new SimpleBooleanProperty(this, "ocupado");

    private final BooleanBinding puedeGuardar;
    private final BooleanBinding puedeBorrar;
    private final StringBinding titulo;
    private final StringBinding motivoCultivoFijo;

    public VariedadesModelo() {
        puedeGuardar = formulario.cambiadoProperty().and(formulario.mensajeProperty().isEmpty()).and(ocupado.not());
        puedeBorrar = seleccionado.isNotNull().and(ocupado.not());
        titulo = Bindings.createStringBinding(() -> seleccionado.get() == null ? "Nueva variedad"
                : "Variedad " + seleccionado.get().nombre(), seleccionado);
        // El cultivo se bloquea al editar mientras no se sepa quién la usa, y queda fijo si la usan melgas o etapas.
        formulario.cultivoBloqueadoProperty().bind(Bindings.createBooleanBinding(
                () -> seleccionado.get() != null && (usos.get() == null || usos.get().fijaCultivo()),
                seleccionado, usos));
        motivoCultivoFijo = Bindings.createStringBinding(() -> {
            UsosVariedad u = usos.get();
            return seleccionado.get() != null && u != null && u.fijaCultivo()
                    ? "Fijo: la usan " + u.descripcionCultivo() + "." : "";
        }, seleccionado, usos);
        seleccionado.addListener((o, antes, v) -> {
            usos.set(null);
            formulario.cargar(v, cultivoFiltro.get());
        });
    }

    /** Texto de uso de la variedad seleccionada. */
    public String textoUsos() {
        UsosVariedad u = usos.get();
        if (seleccionado.get() == null) {
            return "";
        }
        if (u == null) {
            return "Consultando dónde se usa…";
        }
        return u.enUso() ? "La usan " + u.descripcion() + "." : "Sin uso: se puede borrar.";
    }

    /** Programas que cambiarán de nombre al guardar (0 si el nombre no cambia o no se sabe). */
    public int programasARenombrar() {
        UsosVariedad u = usos.get();
        return formulario.cambiaNombre() && u != null ? u.programas() : 0;
    }

    public FormularioVariedad formulario() { return formulario; }
    public ObjectProperty<Variedad> seleccionadoProperty() { return seleccionado; }
    public ObjectProperty<UsosVariedad> usosProperty() { return usos; }
    /** Cultivo del filtro ({@code null} = todos); es el cultivo propuesto para una variedad nueva. */
    public ObjectProperty<Cultivo> cultivoFiltroProperty() { return cultivoFiltro; }
    public BooleanProperty ocupadoProperty() { return ocupado; }
    public BooleanBinding puedeGuardarProperty() { return puedeGuardar; }
    public BooleanBinding puedeBorrarProperty() { return puedeBorrar; }
    public StringBinding tituloProperty() { return titulo; }
    public StringBinding motivoCultivoFijoProperty() { return motivoCultivoFijo; }
}
