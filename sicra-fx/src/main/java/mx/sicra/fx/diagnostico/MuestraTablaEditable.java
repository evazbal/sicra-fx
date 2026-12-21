package mx.sicra.fx.diagnostico;

import java.time.LocalDate;
import java.util.List;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.IntegerProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.scene.control.Label;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import mx.sicra.fx.componentes.TablaFX;

/**
 * Pestaña de muestra de la tabla editable en el Diagnóstico (PLAN «Diseño de la tabla editable»): todos los tipos
 * de columna, una validación, una fila cerrada y un total que se recalcula. Datos de ejemplo, sin base de datos.
 */
final class MuestraTablaEditable {

    private MuestraTablaEditable() {
    }

    /** Fila de ejemplo: una salida de almacén. */
    static final class Salida {
        final String insumo;
        final double existencia;
        final boolean cerrada;
        final ObjectProperty<String> unidad = new SimpleObjectProperty<>();
        final DoubleProperty cantidad = new SimpleDoubleProperty();
        final ObjectProperty<LocalDate> fecha = new SimpleObjectProperty<>();
        final StringProperty lote = new SimpleStringProperty("");
        final IntegerProperty plantas = new SimpleIntegerProperty();
        final BooleanProperty urgente = new SimpleBooleanProperty();

        Salida(String insumo, double existencia, String unidad, double cantidad, LocalDate fecha, String lote,
                int plantas, boolean urgente, boolean cerrada) {
            this.insumo = insumo;
            this.existencia = existencia;
            this.cerrada = cerrada;
            this.unidad.set(unidad);
            this.cantidad.set(cantidad);
            this.fecha.set(fecha);
            this.lote.set(lote);
            this.plantas.set(plantas);
            this.urgente.set(urgente);
        }
    }

    static void montar(VBox contenedor) {
        Label ayuda = new Label("Teclee sobre una celda amarilla para reemplazar su valor; F2 o doble clic para "
                + "corregirlo. Enter confirma y baja, Tab avanza entre editables, Esc revierte. La cantidad no "
                + "puede pasar de la existencia; la fila «cerrada» no se edita.");
        ayuda.setWrapText(true);
        ayuda.getStyleClass().add("text-muted");
        Label total = new Label();
        total.getStyleClass().add("text-bold");

        ObservableList<String> unidades = FXCollections.observableArrayList("KG", "L", "G", "ML", "TON", "PZA");
        LocalDate hoy = LocalDate.now();
        List<Salida> filas = List.of(
                new Salida("NITRATO DE CALCIO", 500, "KG", 120, hoy, "L-01", 0, false, false),
                new Salida("SULFATO DE MAGNESIO", 300, "KG", 80.5, hoy.minusDays(1), "L-02", 0, false, false),
                new Salida("ÁCIDO FÚLVICO", 40, "L", 12, hoy.minusDays(2), "L-01", 0, true, false),
                new Salida("HIJUELO MD2", 60000, "PZA", 45000, hoy.minusDays(3), "L-05", 45000, false, false),
                new Salida("UREA (salida cerrada)", 900, "KG", 250, hoy.minusDays(10), "L-03", 0, false, true),
                new Salida("BORO 10 %", 25, "L", 0, null, "", 0, false, false));

        TablaFX<Salida> tabla = new TablaFX<>();
        tabla.columnaTexto("Insumo", s -> s.insumo).setPrefWidth(170);
        tabla.columnaDecimal("Existencia", s -> s.existencia, 2).setPrefWidth(95);
        tabla.columnaEditableCombo("Unidad", s -> s.unidad, unidades, u -> u)
                .editableSi(s -> !s.cerrada).columna().setMinWidth(70);
        Runnable recalcular = () -> total.setText(String.format("Total capturado: %,.2f", tabla.getDatos().stream()
                .mapToDouble(s -> s.cantidad.get()).sum()));
        tabla.columnaEditableDecimal("Cantidad", s -> s.cantidad, 2)
                .validar((s, v) -> v.doubleValue() > s.existencia
                        ? String.format("No hay tanta existencia (máximo %,.2f).", s.existencia) : null)
                .editableSi(s -> !s.cerrada)
                .alCambiar(s -> recalcular.run()).columna().setPrefWidth(100);
        tabla.columnaEditableFecha("Fecha", s -> s.fecha)
                .validar((s, d) -> d != null && d.isAfter(LocalDate.now()) ? "La fecha no puede ser futura." : null)
                .editableSi(s -> !s.cerrada).columna().setPrefWidth(120);
        tabla.columnaEditableTexto("Lote", s -> s.lote, 10, true).editableSi(s -> !s.cerrada).columna().setMinWidth(70);
        tabla.columnaEditableEntero("Plantas", s -> s.plantas).editableSi(s -> !s.cerrada).columna().setPrefWidth(90);
        tabla.columnaCasilla("Urgente", s -> s.urgente).editableSi(s -> !s.cerrada).columna().setPrefWidth(75);
        tabla.setFilaAtenuada(s -> s.cerrada);
        tabla.setDatos(filas);
        recalcular.run();
        VBox.setVgrow(tabla, Priority.ALWAYS);
        contenedor.getChildren().setAll(ayuda, tabla, total);
    }
}
