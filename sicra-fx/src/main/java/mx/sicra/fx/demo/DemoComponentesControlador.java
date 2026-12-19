package mx.sicra.fx.demo;

import java.math.BigDecimal;
import java.util.List;
import javafx.beans.binding.Bindings;
import javafx.fxml.FXML;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.control.ComboBox;
import mx.sicra.core.servicio.ErrorNegocio;
import mx.sicra.fx.componentes.BarraAccionesFX;
import mx.sicra.fx.componentes.DialogosFX;
import mx.sicra.fx.componentes.FormatosFX;
import mx.sicra.fx.componentes.TablaFX;
import mx.sicra.fx.tema.TemaFX;
import mx.sicra.fx.tema.TemaVisual;

/** Demostración de los componentes con datos en memoria (sin base de datos). */
public class DemoComponentesControlador {

    /** Fila de ejemplo. */
    public record Fila(String ciclo, int lotes, double superficie) {
    }

    private static final String MASCARA = "####-####";

    @FXML private ComboBox<TemaVisual> cmbTema;
    @FXML private TextField txtBuscar;
    @FXML private Label lblConteo;
    @FXML private TablaFX<Fila> tabla;
    @FXML private Label lblModo;
    @FXML private TextField txtCiclo;
    @FXML private TextField txtLotes;
    @FXML private TextField txtSuperficie;
    @FXML private BarraAccionesFX barra;

    @FXML
    private void initialize() {
        cmbTema.getItems().setAll(TemaVisual.EJEMPLOS);
        cmbTema.getSelectionModel().select(TemaFX.tema());

        tabla.columnaTexto("Ciclo", Fila::ciclo);
        tabla.columnaEntero("Lotes", Fila::lotes);
        tabla.columnaDecimal("Superficie (ha)", Fila::superficie, 2);
        tabla.filtrarCon(txtBuscar.textProperty(), Fila::ciclo);
        tabla.setMensajeVacio("Ningún ciclo coincide con la búsqueda");
        tabla.setDatos(List.of(new Fila("2026-2027", 9, 81.8), new Fila("2025-2027", 15, 64.96),
                new Fila("2025-2026", 12, 1234.5), new Fila("2024-2025", 0, 0)));
        tabla.setAlActivar(f -> DialogosFX.informar(tabla, "Fila activada", "Elegiste el ciclo " + f.ciclo() + "."));
        lblConteo.textProperty().bind(Bindings.createStringBinding(
                () -> tabla.filasVisibles().get() + " ciclos", tabla.filasVisibles()));

        txtCiclo.setTextFormatter(FormatosFX.mascara(MASCARA));
        txtLotes.setTextFormatter(FormatosFX.entero());
        txtSuperficie.setTextFormatter(FormatosFX.decimal(2, false));

        tabla.seleccionado().addListener((o, antes, f) -> mostrar(f));
        barra.guardarHabilitadoProperty().bind(Bindings.createBooleanBinding(
                () -> FormatosFX.completa(MASCARA, txtCiclo.getText()), txtCiclo.textProperty()));
        barra.borrarHabilitadoProperty().bind(tabla.seleccionado().isNotNull());
        barra.setOnNuevo(this::nuevo);
        barra.setOnGuardar(this::guardar);
        barra.setOnBorrar(this::borrar);
    }

    private void mostrar(Fila f) {
        lblModo.setText(f == null ? "Nuevo registro" : "Editando " + f.ciclo());
        txtCiclo.setText(f == null ? "" : f.ciclo());
        txtLotes.setText(f == null ? "" : String.valueOf(f.lotes()));
        txtSuperficie.setText(f == null ? "" : BigDecimal.valueOf(f.superficie()).setScale(2).toPlainString());
    }

    private void nuevo() {
        tabla.getSelectionModel().clearSelection();
        mostrar(null);
        txtCiclo.requestFocus();
    }

    private void guardar() {
        BigDecimal sup = FormatosFX.leerDecimal(txtSuperficie.getText());
        Fila nueva = new Fila(txtCiclo.getText(), txtLotes.getText().isEmpty() ? 0 : Integer.parseInt(txtLotes.getText()),
                sup == null ? 0 : sup.doubleValue());
        Fila actual = tabla.seleccionado().get();
        if (actual != null) {
            tabla.getDatos().set(tabla.getDatos().indexOf(actual), nueva);
        } else {
            tabla.getDatos().add(nueva);
        }
        tabla.seleccionar(f -> f.equals(nueva));
        DialogosFX.notificar(tabla, "Ciclo " + nueva.ciclo() + " guardado");
    }

    private void borrar() {
        Fila f = tabla.seleccionado().get();
        DialogosFX.confirmar(tabla, "Borrar ciclo", "¿Borrar el ciclo " + f.ciclo() + "?", "Borrar", true, () -> {
            tabla.getDatos().remove(f);
            DialogosFX.notificar(tabla, "Ciclo " + f.ciclo() + " borrado");
        });
    }

    @FXML private void cambiarTema() { TemaFX.aplicar(cmbTema.getValue()); }

    @FXML private void probarInformar() {
        DialogosFX.informar(tabla, "Información", "Así se ve un mensaje informativo de SiCRA-FX.");
    }

    @FXML private void probarAvisar() {
        DialogosFX.avisar(tabla, "Atención", "El ciclo tiene lotes activos; revise antes de continuar.");
    }

    @FXML private void probarError() {
        DialogosFX.fallo(tabla, "guardar el ciclo", new RuntimeException("Communications link failure (ejemplo)"));
    }

    @FXML private void probarErrorNegocio() {
        DialogosFX.fallo(tabla, "borrar el ciclo",
                new ErrorNegocio("No se puede borrar el ciclo 2026-2027: lo usan 9 lotes y 2 salidas de almacén."));
    }

    @FXML private void probarNotificar() {
        DialogosFX.notificar(tabla, "Cambios guardados");
    }
}
