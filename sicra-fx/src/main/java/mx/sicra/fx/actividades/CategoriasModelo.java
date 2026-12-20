package mx.sicra.fx.actividades;

import java.time.format.DateTimeFormatter;
import javafx.beans.binding.Bindings;
import javafx.beans.binding.BooleanBinding;
import javafx.beans.binding.StringBinding;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleObjectProperty;
import mx.sicra.core.actividades.Actividad;
import mx.sicra.core.actividades.Categoria;
import mx.sicra.core.actividades.CategoriasServicio;

/**
 * Estado de la pantalla Categorías de inversión (maestro-detalle): categoría y actividad seleccionadas, sus
 * formularios, filtro activas/bajas y qué se puede hacer. Sin vista ni base de datos: se prueba con JUnit.
 */
public class CategoriasModelo {

    /** Filtro por estado (aplica a categorías y actividades). */
    public enum FiltroEstado {
        ACTIVAS("Activas"), BAJAS("De baja"), TODAS("Activas y de baja");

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

    private final FormularioCategoria formCategoria = new FormularioCategoria();
    private final FormularioActividad formActividad = new FormularioActividad();
    private final ObjectProperty<Categoria> categoria = new SimpleObjectProperty<>(this, "categoria");
    private final ObjectProperty<Actividad> actividad = new SimpleObjectProperty<>(this, "actividad");
    private final ObjectProperty<FiltroEstado> filtroEstado = new SimpleObjectProperty<>(this, "filtroEstado", FiltroEstado.ACTIVAS);
    private final BooleanProperty ocupado = new SimpleBooleanProperty(this, "ocupado");

    private final BooleanBinding puedeGuardarCategoria, puedeEliminarCategoria, puedeCambiarCategoria;
    private final BooleanBinding puedeNuevaActividad, puedeGuardarActividad, puedeEliminarActividad, puedeCambiarActividad;
    private final StringBinding textoEstadoCategoria, textoEstadoActividad;
    private final StringBinding tituloCategoria, tituloActividad, tituloActividades, usoCategoria, usoActividad;

    public CategoriasModelo() {
        puedeGuardarCategoria = formCategoria.cambiadoProperty().and(formCategoria.mensajeProperty().isEmpty()).and(ocupado.not());
        puedeEliminarCategoria = Bindings.createBooleanBinding(() -> categoria.get() != null
                && categoria.get().actividades() == 0 && !ocupado.get(), categoria, ocupado);
        puedeCambiarCategoria = categoria.isNotNull().and(ocupado.not());
        textoEstadoCategoria = Bindings.createStringBinding(() -> categoria.get() != null && !categoria.get().activo()
                ? "Reactivar" : "Dar de baja", categoria);
        puedeNuevaActividad = Bindings.createBooleanBinding(() -> categoria.get() != null && categoria.get().activo()
                && !ocupado.get(), categoria, ocupado);
        puedeGuardarActividad = formActividad.cambiadoProperty().and(formActividad.mensajeProperty().isEmpty())
                .and(ocupado.not()).and(Bindings.createBooleanBinding(() -> actividad.get() != null
                        || categoria.get() != null && categoria.get().activo(), actividad, categoria));
        puedeEliminarActividad = Bindings.createBooleanBinding(() -> actividad.get() != null
                && actividad.get().usos() == 0 && !ocupado.get(), actividad, ocupado);
        puedeCambiarActividad = actividad.isNotNull().and(ocupado.not());
        textoEstadoActividad = Bindings.createStringBinding(() -> actividad.get() != null && !actividad.get().activo()
                ? "Reactivar" : "Dar de baja", actividad);
        tituloCategoria = Bindings.createStringBinding(() -> {
            Categoria c = categoria.get();
            return c == null ? "Nueva categoría" : c.nombre() + (c.activo() ? "" : "  (de baja)");
        }, categoria);
        tituloActividades = Bindings.createStringBinding(() -> categoria.get() == null ? "Actividades"
                : "Actividades de " + categoria.get().nombre(), categoria);
        tituloActividad = Bindings.createStringBinding(() -> {
            Actividad a = actividad.get();
            return a == null ? "Nueva actividad" : a.nombre() + "  ·  ID " + a.id() + (a.activo() ? "" : "  (de baja)");
        }, actividad);
        usoCategoria = Bindings.createStringBinding(() -> usoCategoria(categoria.get()), categoria);
        usoActividad = Bindings.createStringBinding(() -> usoActividad(actividad.get()), actividad);
        categoria.addListener((o, a, c) -> formCategoria.cargar(c));
        actividad.addListener((o, a, x) -> formActividad.cargar(x, categoria.get()));
    }

    static String usoCategoria(Categoria c) {
        if (c == null) {
            return "";
        }
        String u;
        if (c.actividades() == 0) {
            u = "Sin actividades: se puede eliminar.";
        } else {
            u = c.actividades() + (c.actividades() == 1 ? " actividad" : " actividades") + " (" + c.actividadesActivas()
                    + (c.actividadesActivas() == 1 ? " activa" : " activas") + ")"
                    + (c.usos() == 0 ? ", nunca usadas." : ", usadas " + c.usos() + (c.usos() == 1 ? " vez." : " veces."))
                    + " Para eliminarla, elimine o mueva sus actividades.";
        }
        return c.activo() ? u : "De baja: sus actividades no se ofrecen al capturar. " + u;
    }

    static String usoActividad(Actividad a) {
        if (a == null) {
            return "";
        }
        String u = a.usos() == 0 ? "Nunca se ha usado: se puede eliminar."
                : "Tiene " + CategoriasServicio.usos(a)
                + (a.ultimoUso() == null ? "." : "; la última el " + FECHA.format(a.ultimoUso()) + ".")
                + " No se puede eliminar: si ya no se hace, dele de baja.";
        return a.activo() ? u : "De baja: no se ofrece al capturar y conserva sus registros. " + u;
    }

    public boolean pasaFiltro(boolean activo) {
        FiltroEstado e = filtroEstado.get();
        return !(e == FiltroEstado.ACTIVAS && !activo || e == FiltroEstado.BAJAS && activo);
    }

    /** Las categorías de baja muestran todas sus actividades (todas quedan de baja). */
    public boolean pasaFiltro(Actividad a) {
        Categoria c = categoria.get();
        return c != null && a.idCategoria() == c.id() && (!c.activo() || pasaFiltro(a.activo()));
    }

    public FormularioCategoria formCategoria() { return formCategoria; }
    public FormularioActividad formActividad() { return formActividad; }
    public ObjectProperty<Categoria> categoriaProperty() { return categoria; }
    public ObjectProperty<Actividad> actividadProperty() { return actividad; }
    public ObjectProperty<FiltroEstado> filtroEstadoProperty() { return filtroEstado; }
    public BooleanProperty ocupadoProperty() { return ocupado; }
    public BooleanBinding puedeGuardarCategoriaProperty() { return puedeGuardarCategoria; }
    public BooleanBinding puedeEliminarCategoriaProperty() { return puedeEliminarCategoria; }
    public BooleanBinding puedeCambiarCategoriaProperty() { return puedeCambiarCategoria; }
    public BooleanBinding puedeNuevaActividadProperty() { return puedeNuevaActividad; }
    public BooleanBinding puedeGuardarActividadProperty() { return puedeGuardarActividad; }
    public BooleanBinding puedeEliminarActividadProperty() { return puedeEliminarActividad; }
    public BooleanBinding puedeCambiarActividadProperty() { return puedeCambiarActividad; }
    public StringBinding textoEstadoCategoriaProperty() { return textoEstadoCategoria; }
    public StringBinding textoEstadoActividadProperty() { return textoEstadoActividad; }
    public StringBinding tituloCategoriaProperty() { return tituloCategoria; }
    public StringBinding tituloActividadesProperty() { return tituloActividades; }
    public StringBinding tituloActividadProperty() { return tituloActividad; }
    public StringBinding usoCategoriaProperty() { return usoCategoria; }
    public StringBinding usoActividadProperty() { return usoActividad; }
}
