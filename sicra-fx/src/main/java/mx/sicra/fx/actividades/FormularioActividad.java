package mx.sicra.fx.actividades;

import java.util.Optional;
import javafx.beans.Observable;
import javafx.beans.binding.Bindings;
import javafx.beans.binding.BooleanBinding;
import javafx.beans.binding.StringBinding;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import mx.sicra.core.actividades.Actividad;
import mx.sicra.core.actividades.Categoria;
import mx.sicra.core.actividades.CategoriasServicio;
import mx.sicra.core.actividades.DatosActividad;
import mx.sicra.core.servicio.ErrorNegocio;

/**
 * Formulario de una actividad: nombre, descripción y categoría (cambiarla = mover la actividad). Valida en
 * vivo: nombre repetido en la categoría destino y, si ya se usó, que el destino sea del mismo tipo
 * (distribuible o no).
 */
public class FormularioActividad {

    private final StringProperty nombre = new SimpleStringProperty(this, "nombre", "");
    private final StringProperty descripcion = new SimpleStringProperty(this, "descripcion", "");
    private final ObjectProperty<Categoria> categoria = new SimpleObjectProperty<>(this, "categoria");
    private final ObjectProperty<Actividad> original = new SimpleObjectProperty<>(this, "original");
    /** Categorías a las que se puede asignar (activas, más la propia aunque esté de baja). */
    private final ObservableList<Categoria> categorias = FXCollections.observableArrayList();
    private final ObservableList<Actividad> existentes = FXCollections.observableArrayList();

    private final StringBinding mensaje;
    private final BooleanBinding cambiado;
    private final BooleanBinding seMueve;

    public FormularioActividad() {
        Observable[] todo = {nombre, descripcion, categoria, original, categorias, existentes};
        mensaje = Bindings.createStringBinding(this::calcularMensaje, todo);
        cambiado = Bindings.createBooleanBinding(() -> {
            Optional<DatosActividad> d = datos();
            return d.isPresent() && (original.get() == null || !normalizado(original.get().datos()).equals(d.get()));
        }, todo);
        seMueve = Bindings.createBooleanBinding(() -> original.get() != null && categoria.get() != null
                && categoria.get().id() != original.get().idCategoria(), original, categoria);
    }

    /** Carga una actividad, o deja el formulario vacío en la categoría {@code propuesta}. */
    public void cargar(Actividad a, Categoria propuesta) {
        original.set(a);
        nombre.set(a == null ? "" : a.nombre());
        descripcion.set(a == null ? "" : a.datos().descripcion());
        int idCat = a != null ? a.idCategoria() : propuesta == null ? 0 : propuesta.id();
        categoria.set(categorias.stream().filter(c -> c.id() == idCat).findFirst().orElse(a == null ? propuesta : null));
    }

    public Optional<DatosActividad> datos() {
        try {
            DatosActividad d = CategoriasServicio.validar(capturado());
            return problema(d).isEmpty() ? Optional.of(d) : Optional.empty();
        } catch (ErrorNegocio e) {
            return Optional.empty();
        }
    }

    private DatosActividad capturado() {
        return new DatosActividad(nombre.get(), descripcion.get(), categoria.get() == null ? 0 : categoria.get().id());
    }

    /** Nombre repetido en la categoría destino o movimiento no permitido; '' si está bien. */
    private String problema(DatosActividad d) {
        Actividad o = original.get();
        int propio = o == null ? 0 : o.id();
        Optional<Actividad> rep = existentes.stream().filter(a -> a.id() != propio && a.idCategoria() == d.idCategoria()
                && a.nombre().equalsIgnoreCase(d.nombre())).findFirst();
        if (rep.isPresent()) {
            return "Ya existe la actividad " + rep.get().nombre() + " en " + rep.get().categoria()
                    + (rep.get().activo() ? "." : " (dada de baja: puede reactivarla).");
        }
        Categoria destino = categoria.get();
        if (o != null && destino != null && destino.id() != o.idCategoria() && o.usos() > 0) {
            Categoria origen = categorias.stream().filter(c -> c.id() == o.idCategoria()).findFirst().orElse(null);
            if (origen != null && origen.distribuible() != destino.distribuible()) {
                return o.nombre() + " ya tiene " + CategoriasServicio.usos(o) + ": solo se mueve a una categoría "
                        + (origen.distribuible() ? "distribuible" : "NO distribuible") + " como " + origen.nombre() + ".";
            }
        }
        return "";
    }

    private static DatosActividad normalizado(DatosActividad d) {
        try {
            return CategoriasServicio.validar(d);
        } catch (ErrorNegocio e) {
            return d;
        }
    }

    private String calcularMensaje() {
        if (nombre.get() == null || nombre.get().isBlank()) {
            return "";
        }
        try {
            return problema(CategoriasServicio.validar(capturado()));
        } catch (ErrorNegocio e) {
            return e.getMessage();
        }
    }

    public StringProperty nombreProperty() { return nombre; }
    public StringProperty descripcionProperty() { return descripcion; }
    public ObjectProperty<Categoria> categoriaProperty() { return categoria; }
    public ObjectProperty<Actividad> originalProperty() { return original; }
    public ObservableList<Categoria> categorias() { return categorias; }
    public ObservableList<Actividad> existentes() { return existentes; }
    public StringBinding mensajeProperty() { return mensaje; }
    public BooleanBinding cambiadoProperty() { return cambiado; }
    /** ¿La categoría elegida es distinta de la actual? (guardar = mover). */
    public BooleanBinding seMueveProperty() { return seMueve; }
}
