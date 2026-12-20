package mx.sicra.fx.personal;

import java.text.NumberFormat;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import mx.sicra.core.personal.Empleado;
import mx.sicra.core.personal.GrupoTrabajo;
import mx.sicra.core.personal.PersonalServicio;
import mx.sicra.core.personal.Salario;
import mx.sicra.core.personal.SeleccionPersonal;
import mx.sicra.core.personal.YaAgregados;
import mx.sicra.core.servicio.ErrorNegocio;
import mx.sicra.fx.base.TareaFX;
import mx.sicra.fx.base.VentanaFX;
import mx.sicra.fx.componentes.ComboBuscableFX;
import mx.sicra.fx.componentes.DialogosFX;
import mx.sicra.fx.componentes.SeleccionMultiple;
import mx.sicra.fx.componentes.SelectorFX;

/**
 * Selector de personal (eventos, gastos, aplicaciones, actividades reportadas): casillas por persona, filtro
 * por grupo, búsqueda, las que la pantalla ya tiene bloqueadas, y UN tipo de salario para todas (propone el
 * último que usó el usuario). Devuelve una {@link SeleccionPersonal}; lo abre {@link SelectorPersonalFX}.
 */
public class SelectorPersonalControlador {

    @FXML private SelectorFX<Empleado> selector;
    @FXML private ComboBuscableFX<Salario> cmbSalario;
    @FXML private Label lblTotal;
    @FXML private Button btnElegir;

    private final PersonalServicio servicio = new PersonalServicio();
    private SeleccionMultiple<Empleado> seleccion;
    private List<Empleado> todos = List.of();
    private YaAgregados yaAgregados = YaAgregados.NINGUNO;
    private int idUsuario;

    /** Llamar justo después de cargar el FXML. */
    void configurar(YaAgregados yaAgregados, int idUsuario) {
        this.yaAgregados = yaAgregados;
        this.idUsuario = idUsuario;
        cargar();
    }

    @FXML
    private void initialize() {
        selector.configurar(e -> e.nombre() + " " + e.grupo(), "persona", "personas", true);
        seleccion = selector.multiple(Empleado::id, "ya agregada");
        var id = selector.tabla().columnaTexto("ID", e -> String.valueOf(e.id()));
        id.setComparator(Comparator.comparingInt(Integer::parseInt));
        id.getStyleClass().add("alinear-derecha");
        id.setPrefWidth(70);
        id.setMaxWidth(90);
        selector.columnaConEstado("Nombre de la persona", Empleado::nombre).setPrefWidth(330);
        selector.tabla().columnaTexto("Grupo de trabajo", e -> e.grupo().isEmpty() ? "— sin grupo —" : e.grupo())
                .setPrefWidth(230);
        selector.tabla().setMensajeVacio("Cargando personal…");
        selector.campoBuscar().setPromptText("Buscar persona o grupo…  (Espacio o doble clic marca)");

        cmbSalario.setTexto(Salario::texto);
        cmbSalario.setBuscarEn(Salario::nombre);
        cmbSalario.setDisable(true);
        btnElegir.disableProperty().bind(seleccion.cantidadProperty().isEqualTo(0)
                .or(cmbSalario.valueProperty().isNull()));
        NumberFormat dinero = NumberFormat.getCurrencyInstance(Locale.forLanguageTag("es-MX"));
        dinero.setMinimumFractionDigits(2);
        dinero.setMaximumFractionDigits(2);
        lblTotal.textProperty().bind(Bindings.createStringBinding(() -> {
            int n = seleccion.cantidadProperty().get();
            Salario s = cmbSalario.getValue();
            if (n == 0 || s == null) {
                return "";
            }
            return n + (n == 1 ? " persona × " : " personas × ") + dinero.format(s.precio())
                    + " = " + dinero.format(n * s.precio());
        }, seleccion.cantidadProperty(), cmbSalario.valueProperty()));
    }

    private void cargar() {
        TareaFX.ejecutar(() -> new Object[]{servicio.activos(), servicio.gruposConPersonal(), servicio.salarios()}, r -> {
            @SuppressWarnings("unchecked") List<Empleado> e = (List<Empleado>) r[0];
            @SuppressWarnings("unchecked") List<GrupoTrabajo> g = (List<GrupoTrabajo>) r[1];
            @SuppressWarnings("unchecked") List<Salario> s = (List<Salario>) r[2];
            todos = e;
            seleccion.setBloqueados(yaAgregados.bloqueados());
            selector.setConEtiqueta(x -> yaAgregados.esta(x.id()));
            selector.setFiltro("Todos los grupos", g, (grupo, emp) -> grupo.id() == emp.idGrupo());
            selector.setDatos(e);
            selector.tabla().setMensajeVacio(e.isEmpty() ? "No hay personal activo: regístrelo en Personal de campo"
                    : "Nadie coincide con la búsqueda");
            cmbSalario.setOpciones(s);
            cmbSalario.setDisable(false);
            if (s.isEmpty()) {
                cmbSalario.setPromptText("No hay salarios: registre insumos de MANO DE OBRA con precio");
            }
            PersonalServicio.propuesto(s, RecuerdoSalario.ultimo(idUsuario)).ifPresent(cmbSalario::setValue);
            Platform.runLater(selector.campoBuscar()::requestFocus);
        }, error -> {
            selector.tabla().setMensajeVacio("No se pudo cargar el personal");
            DialogosFX.fallo(selector, "cargar el personal", error);
        });
    }

    @FXML
    private void elegir() {
        try {
            SeleccionPersonal s = PersonalServicio.seleccion(seleccion.marcadas(todos), cmbSalario.getValue(), yaAgregados);
            if (s.descartados().isEmpty()) {
                devolver(s);
                return;
            }
            int n = s.descartados().size();
            StringBuilder nombres = new StringBuilder();
            s.descartados().stream().limit(8).forEach(e -> nombres.append("\n•  ").append(e.nombre()));
            if (n > 8) {
                nombres.append("\n…y ").append(n - 8).append(" más");
            }
            int m = s.empleados().size();
            DialogosFX.confirmar(selector, "Personas con el mismo salario",
                    (n == 1 ? "Esta persona ya tiene" : "Estas " + n + " personas ya tienen") + " el salario «"
                    + s.salario().nombre() + "» en la lista y no se agregarán de nuevo:" + nombres
                    + "\n\nSe agregará" + (m == 1 ? " 1 persona." : "n las otras " + m + "."),
                    m == 1 ? "Agregar 1 persona" : "Agregar " + m + " personas", false, () -> devolver(s));
        } catch (ErrorNegocio e) {
            DialogosFX.avisar(selector, "Seleccionar personal", e.getMessage());
        }
    }

    private void devolver(SeleccionPersonal s) {
        RecuerdoSalario.guardar(idUsuario, s.salario().idInsumo());
        VentanaFX.de(selector).ifPresent(w -> w.cerrarCon(s));
    }

    @FXML
    private void cancelar() {
        VentanaFX.cerrarVentanaDe(selector);
    }
}
