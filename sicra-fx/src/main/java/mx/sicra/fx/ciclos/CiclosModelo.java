package mx.sicra.fx.ciclos;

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
import mx.sicra.core.ciclos.Ciclo;
import mx.sicra.core.ciclos.CicloServicio;
import mx.sicra.core.ciclos.UsosCiclo;
import mx.sicra.core.servicio.ErrorNegocio;

/**
 * Estado de la pantalla de Ciclos (la "M" de la pantalla): qué ciclos hay, cuál está seleccionado, qué se
 * escribe y qué se puede hacer. No conoce la vista ni la base de datos; el controlador lo llena y la vista se
 * enlaza a él. Solo usa propiedades de JavaFX, así que se prueba sin pantalla.
 */
public class CiclosModelo {

    /** Máscara del nombre del ciclo. */
    public static final String MASCARA = "####-####";

    private final ObservableList<Ciclo> ciclos = FXCollections.observableArrayList();
    private final ObjectProperty<Ciclo> seleccionado = new SimpleObjectProperty<>(this, "seleccionado");
    private final StringProperty nombre = new SimpleStringProperty(this, "nombre", "");
    private final ObjectProperty<UsosCiclo> usos = new SimpleObjectProperty<>(this, "usos");
    private final BooleanProperty ocupado = new SimpleBooleanProperty(this, "ocupado");

    private final StringBinding mensaje;
    private final BooleanBinding puedeGuardar;
    private final BooleanBinding puedeBorrar;
    private final StringBinding titulo;

    public CiclosModelo() {
        mensaje = Bindings.createStringBinding(this::calcularMensaje, nombre, seleccionado, ciclos);
        puedeGuardar = Bindings.createBooleanBinding(this::calcularPuedeGuardar, nombre, seleccionado, ocupado,
                mensaje);
        puedeBorrar = seleccionado.isNotNull().and(ocupado.not());
        titulo = Bindings.createStringBinding(
                () -> seleccionado.get() == null ? "Nuevo ciclo" : "Ciclo " + seleccionado.get().nombre(),
                seleccionado);
        // Al cambiar la selección, el campo muestra su nombre y se olvidan los usos del anterior.
        seleccionado.addListener((o, antes, c) -> {
            nombre.set(c == null ? "" : c.nombre());
            usos.set(null);
        });
    }

    /**
     * Problema con lo escrito, para mostrarlo bajo el campo; vacío si está bien o si aún no se termina de
     * escribir (no se regaña a media captura).
     */
    private String calcularMensaje() {
        String n = nombre.get();
        if (n == null || n.length() < MASCARA.length()) {
            return "";
        }
        String valido;
        try {
            valido = CicloServicio.validarNombre(n);
        } catch (ErrorNegocio e) {
            return e.getMessage();
        }
        Ciclo sel = seleccionado.get();
        for (Ciclo c : ciclos) {
            if (c.nombre().equals(valido) && (sel == null || c.id() != sel.id())) {
                return "El ciclo " + valido + " ya existe.";
            }
        }
        return "";
    }

    private boolean calcularPuedeGuardar() {
        String n = nombre.get();
        if (ocupado.get() || n == null || n.length() < MASCARA.length() || !mensaje.get().isEmpty()) {
            return false;
        }
        Ciclo sel = seleccionado.get();
        return sel == null || !sel.nombre().equals(n);   // editando: solo si cambió
    }

    /** {@code true} si guardar cambiaría el nombre de un ciclo ya usado (pide confirmación). */
    public boolean renombraCicloConLotes() {
        Ciclo sel = seleccionado.get();
        return sel != null && sel.lotes() > 0;
    }

    /** Texto de uso del ciclo seleccionado, para el panel de detalle. */
    public String textoUsos() {
        UsosCiclo u = usos.get();
        if (seleccionado.get() == null) {
            return "";
        }
        if (u == null) {
            return "Consultando dónde se usa…";
        }
        return u.enUso() ? "Lo usan " + u.descripcion() + "." : "Sin uso: se puede borrar.";
    }

    public ObservableList<Ciclo> ciclos() { return ciclos; }
    public ObjectProperty<Ciclo> seleccionadoProperty() { return seleccionado; }
    public StringProperty nombreProperty() { return nombre; }
    public ObjectProperty<UsosCiclo> usosProperty() { return usos; }
    public BooleanProperty ocupadoProperty() { return ocupado; }
    public StringBinding mensajeProperty() { return mensaje; }
    public BooleanBinding puedeGuardarProperty() { return puedeGuardar; }
    public BooleanBinding puedeBorrarProperty() { return puedeBorrar; }
    public StringBinding tituloProperty() { return titulo; }
}
