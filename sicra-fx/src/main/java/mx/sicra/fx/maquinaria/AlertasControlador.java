package mx.sicra.fx.maquinaria;

import java.time.LocalDate;
import java.util.List;
import java.util.function.BiConsumer;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TextField;
import mx.sicra.core.maquinaria.AlertaMtto;
import mx.sicra.core.maquinaria.PlanesServicio;
import mx.sicra.core.maquinaria.Semaforo;
import mx.sicra.fx.base.TareaFX;
import mx.sicra.fx.componentes.DialogosFX;
import mx.sicra.fx.componentes.TablaFX;

/**
 * Pestaña Alertas: el semáforo de todos los planes activos de la empresa, calculado por el núcleo
 * ({@link PlanesServicio#alertas}), el mismo que usan el Dashboard, la ficha del equipo y el reporte RP-126.
 */
public class AlertasControlador {

    /** Qué renglones se ven. */
    enum Filtro {
        PENDIENTES("Vencidos y próximos"), VENCIDOS("Solo vencidos"), SIN_DATOS("Sin datos"), TODOS("Todos");

        private final String texto;

        Filtro(String texto) {
            this.texto = texto;
        }

        boolean deja(AlertaMtto a) {
            Semaforo s = a.estado().semaforo();
            return switch (this) {
                case PENDIENTES -> s.requiereAtencion();
                case VENCIDOS -> s == Semaforo.ROJO;
                case SIN_DATOS -> s == Semaforo.SIN_DATOS;
                case TODOS -> true;
            };
        }

        @Override
        public String toString() {
            return texto;
        }
    }

    @FXML private ComboBox<Filtro> cmbFiltro;
    @FXML private TextField txtBuscar;
    @FXML private Label lblVencidos;
    @FXML private Label lblProximos;
    @FXML private Label lblAlDia;
    @FXML private Label lblSinDatos;
    @FXML private TablaFX<AlertaMtto> tabla;
    @FXML private Button btnVerPlan;
    @FXML private Label lblDetalle;

    private final PlanesServicio servicio = new PlanesServicio();
    private final BooleanProperty ocupado = new SimpleBooleanProperty();
    private OpcionesMaquinaria opciones = OpcionesMaquinaria.minimas(0);
    private BiConsumer<Integer, Integer> verPlan = (m, p) -> { };

    @FXML
    private void initialize() {
        cmbFiltro.getItems().setAll(Filtro.values());
        cmbFiltro.setValue(Filtro.PENDIENTES);
        pildora(tabla.columnaTexto("Estado", a -> a.estado().semaforo().etiqueta())).setPrefWidth(100);
        tabla.columnaTexto("Equipo", AlertaMtto::equipo).setPrefWidth(230);
        tabla.columnaTexto("Servicio", AlertaMtto::servicio).setPrefWidth(190);
        tabla.columnaTexto("Situación", a -> a.estado().detalle()).setPrefWidth(250);
        tabla.columnaTexto("Próximo", AlertaMtto::proximo).setPrefWidth(170);
        tabla.columnaTexto("Se cuenta desde", AlertaMtto::referencia).setPrefWidth(240);
        tabla.filtrarCon(txtBuscar.textProperty(), a -> a.equipo() + " " + a.servicio());
        tabla.filtrarTambien(javafx.beans.binding.Bindings.createObjectBinding(() -> {
            Filtro f = cmbFiltro.getValue();
            return f == null ? null : (java.util.function.Predicate<AlertaMtto>) f::deja;
        }, cmbFiltro.valueProperty()));
        tabla.setMensajeVacio("Cargando…");
        tabla.setAlActivar(this::abrirPlan);
        btnVerPlan.disableProperty().bind(tabla.seleccionado().isNull().or(ocupado));
        lblDetalle.textProperty().bind(javafx.beans.binding.Bindings.createStringBinding(() -> {
            AlertaMtto a = tabla.seleccionado().get();
            if (a == null) {
                return "Doble clic en un renglón (o «Ver plan») para revisar o corregir su plan.";
            }
            String l = a.lecturaActual() == null || !a.unidad().llevaLecturas() ? ""
                    : " · Lectura actual " + LecturasControlador.numero(a.lecturaActual()) + " "
                            + a.unidad().abreviatura();
            return a.criterio().texto(a.unidad()) + l;
        }, tabla.seleccionado()));
    }

    void configurar(OpcionesMaquinaria op, BiConsumer<Integer, Integer> verPlan) {
        this.opciones = op;
        this.verPlan = verPlan;
    }

    void refrescar() {
        if (ocupado.get()) {
            return;
        }
        ocupado.set(true);
        TareaFX.ejecutar(() -> servicio.alertas(opciones.idEmpresa(), LocalDate.now()), l -> {
            ocupado.set(false);
            AlertaMtto sel = tabla.seleccionado().get();
            tabla.setDatos(l);
            contar(l);
            tabla.setMensajeVacio(l.isEmpty() ? "No hay planes activos: créelos en la pestaña Planes"
                    : "Nada por atender con este filtro");
            if (sel != null) {
                tabla.seleccionar(a -> a.idPlan() == sel.idPlan());
            }
        }, error -> {
            ocupado.set(false);
            DialogosFX.fallo(tabla, "calcular las alertas", error);
        });
    }

    private void contar(List<AlertaMtto> l) {
        lblVencidos.setText(cuenta(l, Semaforo.ROJO, "vencido", "vencidos"));
        lblProximos.setText(cuenta(l, Semaforo.AMARILLO, "próximo", "próximos"));
        lblAlDia.setText(cuenta(l, Semaforo.VERDE, "al día", "al día"));
        lblSinDatos.setText(cuenta(l, Semaforo.SIN_DATOS, "sin datos", "sin datos"));
    }

    private static String cuenta(List<AlertaMtto> l, Semaforo s, String uno, String varios) {
        long n = l.stream().filter(a -> a.estado().semaforo() == s).count();
        return n + " " + (n == 1 ? uno : varios);
    }

    @FXML
    private void verPlan() {
        abrirPlan(tabla.seleccionado().get());
    }

    private void abrirPlan(AlertaMtto a) {
        if (a != null) {
            verPlan.accept(a.idMaquinaria(), a.idPlan());
        }
    }

    /** Pinta la columna como píldora del semáforo (VENCIDO, PRÓXIMO, OK, SIN DATOS, INACTIVO). */
    static <T> TableColumn<T, String> pildora(TableColumn<T, String> col) {
        col.setCellFactory(c -> new TableCell<>() {
            private final Label lbl = new Label();

            {
                lbl.getStyleClass().add("pildora-mtto");
                setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
            }

            @Override
            protected void updateItem(String s, boolean vacio) {
                super.updateItem(s, vacio);
                if (vacio || s == null || s.isEmpty()) {
                    setGraphic(null);
                    return;
                }
                lbl.setText(s);
                lbl.getStyleClass().removeAll("verde", "amarillo", "rojo", "sin-datos", "inactivo");
                lbl.getStyleClass().add(clase(s));
                setGraphic(lbl);
            }
        });
        return col;
    }

    static String clase(String etiqueta) {
        for (Semaforo s : Semaforo.values()) {
            if (s.etiqueta().equals(etiqueta)) {
                return switch (s) {
                    case ROJO -> "rojo";
                    case AMARILLO -> "amarillo";
                    case VERDE -> "verde";
                    case SIN_DATOS -> "sin-datos";
                };
            }
        }
        return "inactivo";
    }
}
