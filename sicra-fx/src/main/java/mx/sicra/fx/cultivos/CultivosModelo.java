package mx.sicra.fx.cultivos;

import javafx.beans.binding.Bindings;
import javafx.beans.binding.BooleanBinding;
import javafx.beans.binding.StringBinding;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleObjectProperty;
import mx.sicra.core.cultivos.FichaCultivo;

/**
 * Estado del Catálogo de cultivos: formulario, seleccionado, filtro activos/bajas y qué se puede hacer. Sin
 * vista ni base de datos: se prueba con JUnit.
 */
public class CultivosModelo {

    /** Filtro por estado del cultivo. */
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

    private final FormularioCultivo formulario = new FormularioCultivo();
    private final ObjectProperty<FichaCultivo> seleccionado = new SimpleObjectProperty<>(this, "seleccionado");
    private final ObjectProperty<FiltroEstado> filtroEstado = new SimpleObjectProperty<>(this, "filtroEstado", FiltroEstado.ACTIVOS);
    private final BooleanProperty ocupado = new SimpleBooleanProperty(this, "ocupado");

    private final BooleanBinding puedeGuardar;
    private final BooleanBinding puedeEliminar;
    private final BooleanBinding puedeCambiarEstado;
    private final StringBinding textoCambiarEstado;
    private final StringBinding titulo;
    private final StringBinding textoUso;

    public CultivosModelo() {
        puedeGuardar = formulario.cambiadoProperty().and(formulario.mensajeProperty().isEmpty()).and(ocupado.not());
        puedeEliminar = Bindings.createBooleanBinding(() -> seleccionado.get() != null
                && seleccionado.get().usos().isEmpty() && !ocupado.get(), seleccionado, ocupado);
        puedeCambiarEstado = seleccionado.isNotNull().and(ocupado.not());
        textoCambiarEstado = Bindings.createStringBinding(() -> seleccionado.get() != null && !seleccionado.get().activo()
                ? "Reactivar" : "Dar de baja", seleccionado);
        titulo = Bindings.createStringBinding(() -> {
            FichaCultivo f = seleccionado.get();
            return f == null ? "Nuevo cultivo" : f.nombre() + "  ·  ID " + f.id() + (f.activo() ? "" : "  (de baja)");
        }, seleccionado);
        textoUso = Bindings.createStringBinding(() -> uso(seleccionado.get()), seleccionado);
        seleccionado.addListener((o, antes, f) -> formulario.cargar(f));
    }

    /** «Lo usan 3 lotes y 2 variedades. …» y, si está de baja, qué significa. */
    static String uso(FichaCultivo f) {
        if (f == null) {
            return "";
        }
        String u = f.usos().isEmpty() ? "Nada lo usa todavía: se puede eliminar."
                : "Lo usan " + f.usadoEn() + ". No se puede eliminar: si ya no se siembra, dele de baja.";
        return f.activo() ? u : "De baja: no se ofrece al registrar lotes y conserva su información. " + u;
    }

    public boolean pasaFiltro(FichaCultivo f) {
        FiltroEstado e = filtroEstado.get();
        return !(e == FiltroEstado.ACTIVOS && !f.activo() || e == FiltroEstado.BAJAS && f.activo());
    }

    public FormularioCultivo formulario() { return formulario; }
    public ObjectProperty<FichaCultivo> seleccionadoProperty() { return seleccionado; }
    public ObjectProperty<FiltroEstado> filtroEstadoProperty() { return filtroEstado; }
    public BooleanProperty ocupadoProperty() { return ocupado; }
    public BooleanBinding puedeGuardarProperty() { return puedeGuardar; }
    public BooleanBinding puedeEliminarProperty() { return puedeEliminar; }
    public BooleanBinding puedeCambiarEstadoProperty() { return puedeCambiarEstado; }
    public StringBinding textoCambiarEstadoProperty() { return textoCambiarEstado; }
    public StringBinding tituloProperty() { return titulo; }
    public StringBinding textoUsoProperty() { return textoUso; }
}
