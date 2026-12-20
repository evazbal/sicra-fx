package mx.sicra.fx.proveedores;

import java.time.format.DateTimeFormatter;
import javafx.beans.binding.Bindings;
import javafx.beans.binding.BooleanBinding;
import javafx.beans.binding.StringBinding;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleObjectProperty;
import mx.sicra.core.proveedores.FichaProveedor;
import mx.sicra.core.proveedores.ProveedoresServicio;

/**
 * Estado del catálogo de Proveedores: formulario, seleccionado, filtro activos/bajas y qué se puede hacer.
 * Sin vista ni base de datos: se prueba con JUnit.
 */
public class ProveedoresModelo {

    /** Filtro por estado del proveedor. */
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

    static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final FormularioProveedor formulario = new FormularioProveedor();
    private final ObjectProperty<FichaProveedor> seleccionado = new SimpleObjectProperty<>(this, "seleccionado");
    private final ObjectProperty<FiltroEstado> filtroEstado = new SimpleObjectProperty<>(this, "filtroEstado", FiltroEstado.ACTIVOS);
    private final BooleanProperty ocupado = new SimpleBooleanProperty(this, "ocupado");

    private final BooleanBinding puedeGuardar;
    private final BooleanBinding puedeEliminar;
    private final BooleanBinding puedeCambiarEstado;
    private final StringBinding textoCambiarEstado;
    private final StringBinding titulo;
    private final StringBinding textoUso;

    public ProveedoresModelo() {
        puedeGuardar = formulario.cambiadoProperty().and(formulario.mensajeProperty().isEmpty()).and(ocupado.not());
        puedeEliminar = Bindings.createBooleanBinding(() -> seleccionado.get() != null
                && seleccionado.get().usos() == 0 && !ocupado.get(), seleccionado, ocupado);
        puedeCambiarEstado = seleccionado.isNotNull().and(ocupado.not());
        textoCambiarEstado = Bindings.createStringBinding(() -> seleccionado.get() != null && !seleccionado.get().activo()
                ? "Reactivar" : "Dar de baja", seleccionado);
        titulo = Bindings.createStringBinding(() -> {
            FichaProveedor f = seleccionado.get();
            return f == null ? "Nuevo proveedor" : f.razonSocial() + "  ·  ID " + f.id() + (f.activo() ? "" : "  (de baja)");
        }, seleccionado);
        textoUso = Bindings.createStringBinding(() -> uso(seleccionado.get()), seleccionado);
        seleccionado.addListener((o, antes, f) -> formulario.cargar(f));
    }

    /** «Tiene 3 entradas de almacén; la última el 12/03/2025. …» y, si está de baja, qué significa. */
    static String uso(FichaProveedor f) {
        if (f == null) {
            return "";
        }
        String u = f.usos() == 0 ? "Sin movimientos: se puede eliminar."
                : "Tiene " + ProveedoresServicio.usos(f)
                + (f.ultimoMovimiento() == null ? "." : "; el último el " + FECHA.format(f.ultimoMovimiento()) + ".")
                + " No se puede eliminar: si ya no le compra, dele de baja.";
        return f.activo() ? u : "De baja: no aparece al elegir proveedor y conserva sus movimientos. " + u;
    }

    public boolean pasaFiltro(FichaProveedor f) {
        FiltroEstado e = filtroEstado.get();
        return !(e == FiltroEstado.ACTIVOS && !f.activo() || e == FiltroEstado.BAJAS && f.activo());
    }

    public FormularioProveedor formulario() { return formulario; }
    public ObjectProperty<FichaProveedor> seleccionadoProperty() { return seleccionado; }
    public ObjectProperty<FiltroEstado> filtroEstadoProperty() { return filtroEstado; }
    public BooleanProperty ocupadoProperty() { return ocupado; }
    public BooleanBinding puedeGuardarProperty() { return puedeGuardar; }
    public BooleanBinding puedeEliminarProperty() { return puedeEliminar; }
    public BooleanBinding puedeCambiarEstadoProperty() { return puedeCambiarEstado; }
    public StringBinding textoCambiarEstadoProperty() { return textoCambiarEstado; }
    public StringBinding tituloProperty() { return titulo; }
    public StringBinding textoUsoProperty() { return textoUso; }
}
