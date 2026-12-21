package mx.sicra.fx.insumos;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import javafx.beans.Observable;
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
import mx.sicra.core.insumos.catalogo.CandidatoComponente;
import mx.sicra.core.insumos.catalogo.CatalogoInsumos;
import mx.sicra.core.insumos.catalogo.ComponenteMezcla;
import mx.sicra.core.insumos.catalogo.ContenidoIA;
import mx.sicra.core.insumos.catalogo.DatosInsumo;
import mx.sicra.core.insumos.catalogo.FichaInsumo;
import mx.sicra.core.insumos.catalogo.IngredienteActivo;
import mx.sicra.core.insumos.catalogo.InsumosCatalogoServicio;
import mx.sicra.core.insumos.catalogo.Nutrientes;
import mx.sicra.core.insumos.catalogo.ResultadoMezcla;
import mx.sicra.core.insumos.catalogo.UnidadIA;
import mx.sicra.core.insumos.catalogo.UnidadMedida;
import mx.sicra.core.servicio.ErrorNegocio;

/**
 * Estado del formulario de un insumo (pestañas General, Nutrientes y fisicoquímicas, Ingredientes activos y
 * Mezcla). Valida en vivo con las MISMAS reglas del servicio ({@link InsumosCatalogoServicio#validar}). Sin
 * pantalla: se prueba con JUnit.
 */
public class FormularioInsumo {

    /** Etiquetas de los 22 campos de {@link Nutrientes}, en su orden. */
    public static final List<String> ETIQUETAS_N = List.of("N", "P₂O₅", "K₂O", "CaO", "MgO", "S", "Zn", "B", "Fe",
            "Cu", "Mn", "Mo", "Co", "Si", "Ác. húmicos", "Ác. fúlvicos", "NO3 (% del N)", "NH4 (% del N)",
            "Urea (% del N)", "Cl", "Na", "HCO3");

    /** Un renglón de ingrediente activo. */
    public static final class FilaIA {
        final ObjectProperty<IngredienteActivo> ingrediente = new SimpleObjectProperty<>();
        final StringProperty concentracion = new SimpleStringProperty("");
        final ObjectProperty<UnidadIA> unidad = new SimpleObjectProperty<>(UnidadIA.PPM);

        public ObjectProperty<IngredienteActivo> ingredienteProperty() { return ingrediente; }
        public StringProperty concentracionProperty() { return concentracion; }
        public ObjectProperty<UnidadIA> unidadProperty() { return unidad; }
    }

    /** Un renglón de la receta. */
    public static final class FilaComponente {
        final ObjectProperty<CandidatoComponente> componente = new SimpleObjectProperty<>();
        final StringProperty cantidad = new SimpleStringProperty("");

        public ObjectProperty<CandidatoComponente> componenteProperty() { return componente; }
        public StringProperty cantidadProperty() { return cantidad; }
    }

    private final StringProperty nombre = new SimpleStringProperty(this, "nombre", "");
    private final StringProperty marca = new SimpleStringProperty(this, "marca", "");
    private final ObjectProperty<String> categoria = new SimpleObjectProperty<>(this, "categoria");
    private final ObjectProperty<String> formulacion = new SimpleObjectProperty<>(this, "formulacion");
    private final ObjectProperty<String> estado = new SimpleObjectProperty<>(this, "estado", "");
    private final ObjectProperty<UnidadMedida> unidad = new SimpleObjectProperty<>(this, "unidad", UnidadMedida.SIN_ESPECIFICAR);
    private final StringProperty iaTexto = new SimpleStringProperty(this, "iaTexto", "");
    private final StringProperty ce = new SimpleStringProperty(this, "ce", "");
    private final StringProperty solubilidad = new SimpleStringProperty(this, "solubilidad", "");
    private final StringProperty ph = new SimpleStringProperty(this, "ph", "");
    private final StringProperty densidad = new SimpleStringProperty(this, "densidad", "");
    private final ObjectProperty<String> familia = new SimpleObjectProperty<>(this, "familia", "");
    private final ObjectProperty<String> proteccion = new SimpleObjectProperty<>(this, "proteccion",
            CatalogoInsumos.GRADOS_PROTECCION.get(0));
    private final StringProperty precio = new SimpleStringProperty(this, "precio", "");
    private final ObjectProperty<LocalDate> fecha = new SimpleObjectProperty<>(this, "fecha", LocalDate.now());
    private final StringProperty[] nutrientes = new StringProperty[22];
    private final BooleanProperty mezcla = new SimpleBooleanProperty(this, "mezcla");
    private final ObservableList<FilaIA> ingredientes = FXCollections.observableArrayList(
            f -> new Observable[]{f.ingrediente, f.concentracion, f.unidad});
    private final ObservableList<FilaComponente> componentes = FXCollections.observableArrayList(
            f -> new Observable[]{f.componente, f.cantidad});
    private final ObjectProperty<FichaInsumo> original = new SimpleObjectProperty<>(this, "original");
    private final StringProperty resumenMezcla = new SimpleStringProperty(this, "resumenMezcla", "");
    private final BooleanProperty sucio = new SimpleBooleanProperty(this, "sucio");

    private final ObservableList<String> categorias = FXCollections.observableArrayList(CatalogoInsumos.CATEGORIAS);
    private final ObservableList<UnidadMedida> unidades = FXCollections.observableArrayList();
    private final ObservableList<IngredienteActivo> catalogoIA = FXCollections.observableArrayList();
    private final ObservableList<CandidatoComponente> candidatos = FXCollections.observableArrayList();

    private final StringBinding mensaje;
    private final BooleanBinding alta;
    private final BooleanBinding categoriaEditable;
    private final BooleanBinding composicionEditable;
    private final BooleanBinding precioEditable;
    private boolean cargando;

    public FormularioInsumo() {
        for (int i = 0; i < 22; i++) {
            nutrientes[i] = new SimpleStringProperty(this, "n" + i, "");
        }
        List<Observable> todo = new ArrayList<>(List.of(nombre, marca, categoria, formulacion, estado, unidad, iaTexto,
                ce, solubilidad, ph, densidad, familia, proteccion, precio, fecha, mezcla, ingredientes, componentes));
        todo.addAll(List.of(nutrientes));
        Observable[] deps = todo.toArray(Observable[]::new);
        List<Observable> conOriginal = new ArrayList<>(todo);
        conOriginal.add(original);
        mensaje = Bindings.createStringBinding(this::calcularMensaje, conOriginal.toArray(Observable[]::new));
        alta = original.isNull();
        categoriaEditable = Bindings.createBooleanBinding(() -> original.get() == null
                || !CatalogoInsumos.NUTRIENTE.equals(original.get().datos().categoria()), original);
        composicionEditable = Bindings.createBooleanBinding(() -> CatalogoInsumos.llevaComposicion(categoria.get())
                && !mezcla.get(), categoria, mezcla);
        precioEditable = alta.and(mezcla.not());
        for (Observable o : deps) {
            o.addListener(x -> {
                if (!cargando) {
                    sucio.set(true);
                }
            });
        }
        mezcla.addListener((o, a, es) -> {
            if (es && !cargando) {
                unidades.stream().filter(u -> "KG".equalsIgnoreCase(u.clave())).findFirst().ifPresent(unidad::set);
                if (estado.get() == null || estado.get().isEmpty()) {
                    estado.set("SOLIDO");
                }
            }
            if (!es) {
                resumenMezcla.set("");
            }
        });
    }

    // ------------------------------------------------------------------ cargar

    /** Carga un insumo para editarlo, o deja el formulario vacío ({@code null}). */
    public void cargar(FichaInsumo f) {
        cargando = true;
        try {
            original.set(f);
            DatosInsumo d = f == null ? null : f.datos();
            // Un insumo ya registrado que no es NUTRIENTE no puede pasar a NUTRIENTE: no se ofrece.
            List<String> cats = new ArrayList<>(CatalogoInsumos.CATEGORIAS);
            if (d != null && !CatalogoInsumos.NUTRIENTE.equals(d.categoria())) {
                cats.remove(CatalogoInsumos.NUTRIENTE);
            }
            if (d != null && d.categoria() != null && !cats.contains(d.categoria())) {
                cats.add(d.categoria());   // una categoría vieja que ya no está en la lista
            }
            categorias.setAll(cats);
            nombre.set(d == null ? "" : n(d.nombre()));
            marca.set(d == null ? "" : n(d.fabricante()));
            categoria.set(d == null ? null : d.categoria());
            formulacion.set(d == null || d.formulacion() <= 0 ? null : CatalogoInsumos.formulacion(d.formulacion()));
            estado.set(d == null || d.estadoFisico() == null ? "" : d.estadoFisico());
            unidad.set(d == null ? UnidadMedida.SIN_ESPECIFICAR : unidades.stream().filter(u -> u.id() == d.idUnidad())
                    .findFirst().orElse(UnidadMedida.SIN_ESPECIFICAR));
            iaTexto.set(d == null ? "" : n(d.ingredienteActivoTexto()));
            ce.set(d == null ? "" : numero(d.ce()));
            solubilidad.set(d == null ? "" : numero(d.solubilidad()));
            ph.set(d == null ? "" : numero(d.ph()));
            densidad.set(d == null ? "" : numero(d.densidad()));
            familia.set(d == null ? "" : n(d.familia()));
            proteccion.set(CatalogoInsumos.GRADOS_PROTECCION.get(d == null || d.proteccion() < 0
                    || d.proteccion() >= CatalogoInsumos.GRADOS_PROTECCION.size() ? 0 : d.proteccion()));
            double[] v = d == null ? Nutrientes.VACIOS.valores() : d.nutrientes().valores();
            for (int i = 0; i < 22; i++) {
                nutrientes[i].set(numero(v[i]));
            }
            ingredientes.setAll(d == null ? List.of() : d.ingredientes().stream().map(this::fila).toList());
            mezcla.set(d != null && d.mezcla());
            componentes.setAll(d == null ? List.of() : d.componentes().stream().map(c -> {
                FilaComponente r = new FilaComponente();
                r.componente.set(candidatos.stream().filter(x -> x.id() == c.idInsumo()).findFirst()
                        .orElse(new CandidatoComponente(c.idInsumo(), c.nombre(), c.idUnidad(), c.unidadClave())));
                r.cantidad.set(numero(c.cantidad()));
                return r;
            }).toList());
            if (f == null || f.ultimoPrecio() == null) {
                precio.set("");
                fecha.set(f == null ? LocalDate.now() : null);
            } else {
                precio.set(BigDecimal.valueOf(f.ultimoPrecio().precio()).setScale(2, RoundingMode.HALF_UP).toPlainString());
                fecha.set(f.ultimoPrecio().fecha());
            }
            resumenMezcla.set("");
            sucio.set(false);
        } finally {
            cargando = false;
        }
    }

    private FilaIA fila(ContenidoIA c) {
        FilaIA r = new FilaIA();
        r.ingrediente.set(catalogoIA.stream().filter(x -> x.id() == c.idIngrediente()).findFirst()
                .orElse(new IngredienteActivo(c.idIngrediente(), c.nombre(), null, null, false)));
        r.concentracion.set(c.concentracion().stripTrailingZeros().toPlainString());
        r.unidad.set(c.unidad());
        return r;
    }

    /** Vuelca la derivación de la mezcla (composición, ingredientes y costo) a los campos de solo lectura. */
    public void aplicarDerivado(ResultadoMezcla r) {
        double[] v = r.nutrientes().valores();
        for (int i = 0; i < 22; i++) {
            nutrientes[i].set(numero(v[i]));
        }
        ingredientes.setAll(r.ingredientes().stream().map(this::fila).toList());
        precio.set(BigDecimal.valueOf(r.precioPorKg()).setScale(2, RoundingMode.HALF_UP).toPlainString());
        NumberFormat dinero = NumberFormat.getCurrencyInstance(Locale.forLanguageTag("es-MX"));
        resumenMezcla.set("Costo derivado: " + dinero.format(r.precioPorKg()) + "/kg  ·  masa del lote: "
                + BigDecimal.valueOf(r.masaTotalKg()).setScale(2, RoundingMode.HALF_UP).toPlainString() + " kg");
    }

    public FilaIA agregarIngrediente() {
        FilaIA f = new FilaIA();
        ingredientes.add(f);
        return f;
    }

    public FilaComponente agregarComponente() {
        FilaComponente f = new FilaComponente();
        componentes.add(f);
        return f;
    }

    // ------------------------------------------------------------------ leer y validar

    /** Lo capturado, ya validado; vacío si algo falta o no cuadra (ver {@link #mensajeProperty()}). */
    public Optional<DatosInsumo> datos() {
        try {
            return Optional.of(InsumosCatalogoServicio.validar(leer(), categoriaOriginal()));
        } catch (ErrorNegocio e) {
            return Optional.empty();
        }
    }

    /** Receta capturada (para «Derivar ahora»); lanza {@link ErrorNegocio} si un renglón no se puede leer. */
    public List<ComponenteMezcla> receta() {
        List<ComponenteMezcla> l = new ArrayList<>();
        for (FilaComponente f : componentes) {
            CandidatoComponente c = f.componente.get();
            String nombreC = c == null ? "(sin elegir)" : c.nombre();
            l.add(new ComponenteMezcla(c == null ? 0 : c.id(), nombreC, num(f.cantidad.get(), "La cantidad de " + nombreC),
                    c == null ? 0 : c.idUnidad(), c == null ? null : c.unidadClave()));
        }
        return l;
    }

    public double precioCapturado() {
        return num(precio.get(), "El precio");
    }

    private String categoriaOriginal() {
        return original.get() == null ? null : original.get().datos().categoria();
    }

    DatosInsumo leer() {
        double[] v = new double[22];
        for (int i = 0; i < 22; i++) {
            v[i] = num(nutrientes[i].get(), ETIQUETAS_N.get(i));
        }
        List<ContenidoIA> ia = new ArrayList<>();
        for (FilaIA f : ingredientes) {
            IngredienteActivo i = f.ingrediente.get();
            String nom = i == null ? "(sin elegir)" : i.nombre();
            BigDecimal c = f.concentracion.get() == null || f.concentracion.get().isBlank() ? BigDecimal.ZERO
                    : dec(f.concentracion.get(), "La concentración de " + nom);
            ia.add(new ContenidoIA(i == null ? 0 : i.id(), nom, c, f.unidad.get()));
        }
        int form = formulacion.get() == null ? 0 : CatalogoInsumos.FORMULACIONES.indexOf(formulacion.get());
        return new DatosInsumo(nombre.get(), marca.get(), categoria.get() == null ? "" : categoria.get(), Math.max(form, 0),
                estado.get(), unidad.get() == null ? 0 : unidad.get().id(), iaTexto.get(), num(ce.get(), "La C.E."),
                num(solubilidad.get(), "La solubilidad"), num(ph.get(), "El pH"), num(densidad.get(), "La densidad"),
                familia.get() == null ? "" : familia.get(),
                Math.max(0, CatalogoInsumos.GRADOS_PROTECCION.indexOf(proteccion.get())), Nutrientes.de(v), ia,
                mezcla.get(), mezcla.get() ? receta() : List.of());
    }

    private String calcularMensaje() {
        if (original.get() == null && nombre.get().isBlank() && marca.get().isBlank() && categoria.get() == null) {
            return "";   // formulario en blanco: no regañar antes de empezar
        }
        try {
            InsumosCatalogoServicio.validar(leer(), categoriaOriginal());
            if (original.get() == null && !mezcla.get()) {
                InsumosCatalogoServicio.validarPrecio(precioCapturado(), fecha.get());
            }
            return "";
        } catch (ErrorNegocio e) {
            return e.getMessage();
        }
    }

    private static double num(String s, String que) {
        return s == null || s.isBlank() ? 0 : dec(s, que).doubleValue();
    }

    private static BigDecimal dec(String s, String que) {
        try {
            return new BigDecimal(s.trim().replace(',', '.'));
        } catch (NumberFormatException e) {
            throw new ErrorNegocio(que + " no es un número válido.");
        }
    }

    private static String n(String s) {
        return s == null ? "" : s;
    }

    /** 0 → vacío; un FLOAT de la base sin los decimales basura (17.24, no 17.2399997…), hasta 6 decimales. */
    static String numero(double v) {
        if (v == 0 || Double.isNaN(v)) {
            return "";
        }
        BigDecimal b = new BigDecimal(Float.toString((float) v)).setScale(6, RoundingMode.HALF_UP).stripTrailingZeros();
        return b.toPlainString();
    }

    // ------------------------------------------------------------------ propiedades

    public StringProperty nombreProperty() { return nombre; }
    public StringProperty marcaProperty() { return marca; }
    public ObjectProperty<String> categoriaProperty() { return categoria; }
    public ObjectProperty<String> formulacionProperty() { return formulacion; }
    public ObjectProperty<String> estadoProperty() { return estado; }
    public ObjectProperty<UnidadMedida> unidadProperty() { return unidad; }
    public StringProperty iaTextoProperty() { return iaTexto; }
    public StringProperty ceProperty() { return ce; }
    public StringProperty solubilidadProperty() { return solubilidad; }
    public StringProperty phProperty() { return ph; }
    public StringProperty densidadProperty() { return densidad; }
    public ObjectProperty<String> familiaProperty() { return familia; }
    public ObjectProperty<String> proteccionProperty() { return proteccion; }
    public StringProperty precioProperty() { return precio; }
    public ObjectProperty<LocalDate> fechaProperty() { return fecha; }
    public StringProperty nutriente(int i) { return nutrientes[i]; }
    public BooleanProperty mezclaProperty() { return mezcla; }
    public ObservableList<FilaIA> ingredientes() { return ingredientes; }
    public ObservableList<FilaComponente> componentes() { return componentes; }
    public ObjectProperty<FichaInsumo> originalProperty() { return original; }
    public StringProperty resumenMezclaProperty() { return resumenMezcla; }
    public BooleanProperty sucioProperty() { return sucio; }
    public ObservableList<String> categorias() { return categorias; }
    public ObservableList<UnidadMedida> unidades() { return unidades; }
    public ObservableList<IngredienteActivo> catalogoIA() { return catalogoIA; }
    public ObservableList<CandidatoComponente> candidatos() { return candidatos; }
    public StringBinding mensajeProperty() { return mensaje; }
    public BooleanBinding altaProperty() { return alta; }
    public BooleanBinding categoriaEditableProperty() { return categoriaEditable; }
    public BooleanBinding composicionEditableProperty() { return composicionEditable; }
    public BooleanBinding precioEditableProperty() { return precioEditable; }
}
