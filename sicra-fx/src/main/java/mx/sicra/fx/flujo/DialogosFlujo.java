package mx.sicra.fx.flujo;

import java.sql.Connection;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import javafx.beans.binding.Bindings;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import mx.sicra.core.datos.ProveedorConexion;
import mx.sicra.core.flujo.FlujoEfectivoDAO;
import mx.sicra.core.flujo.FlujoEfectivoDAO.Concepto;
import mx.sicra.core.flujo.FlujoEfectivoDAO.MelgaRevision;
import mx.sicra.core.flujo.FlujoEfectivoDAO.Protocolo;
import mx.sicra.fx.componentes.DialogosFX;
import mx.sicra.fx.componentes.FormatosFX;
import mx.sicra.fx.componentes.TablaFX;
import mx.sicra.fx.flujo.OpcionesFlujo.ParteReporte;

/** Diálogos de la pantalla de Flujo (dentro de la propia pantalla). */
final class DialogosFlujo {

    private DialogosFlujo() {
    }

    /** Qué lleva el PDF además de la tabla; recuerda la elección en {@code partes}. */
    static void partesPdf(FlujoPantalla p, Set<ParteReporte> partes, Consumer<Set<ParteReporte>> alAceptar) {
        Map<ParteReporte, CheckBox> casillas = new LinkedHashMap<>();
        VBox v = new VBox(4);
        Label intro = new Label("La tabla del resumen va siempre. Elija qué más incluir:");
        intro.setWrapText(true);
        v.getChildren().add(intro);
        String grupo = null;
        for (ParteReporte parte : ParteReporte.values()) {
            if (!parte.grupo().equals(grupo)) {
                grupo = parte.grupo();
                Label g = new Label(grupo);
                g.getStyleClass().add("title-4");
                g.setPadding(new Insets(6, 0, 0, 0));
                v.getChildren().add(g);
            }
            CheckBox c = new CheckBox(parte.texto());
            c.setSelected(partes.contains(parte));
            casillas.put(parte, c);
            v.getChildren().add(c);
        }
        Button todas = new Button("Todas");
        todas.setOnAction(e -> casillas.values().forEach(c -> c.setSelected(true)));
        Button ninguna = new Button("Ninguna");
        ninguna.setOnAction(e -> casillas.values().forEach(c -> c.setSelected(false)));
        HBox atajos = new HBox(6, todas, ninguna);
        atajos.setPadding(new Insets(8, 0, 0, 0));
        v.getChildren().add(atajos);
        DialogosFX.formulario(p.nodo(), "Reporte PDF del flujo", v, "Generar PDF", new SimpleBooleanProperty(true), () -> {
            Set<ParteReporte> elegidas = EnumSet.noneOf(ParteReporte.class);
            casillas.forEach((parte, c) -> {
                if (c.isSelected()) {
                    elegidas.add(parte);
                }
            });
            partes.clear();
            partes.addAll(elegidas);
            alAceptar.accept(EnumSet.copyOf(partes.isEmpty() ? EnumSet.noneOf(ParteReporte.class) : partes));
        }, null, 460);
    }

    /** Plantilla de protocolo por cultivo (de los cultivos con melgas pendientes); se graba al aceptar. */
    static void protocolos(FlujoPantalla p) {
        int esc = p.idEscenario();
        int cultivo = p.idCultivo();
        p.ejecutar(() -> {
            try (Connection c = ProveedorConexion.POOL.abrir()) {
                List<int[]> cultivos = FlujoEfectivoDAO.cultivosConMelgas(cultivo, c);
                Map<Integer, Integer> actual = FlujoEfectivoDAO.listarAsignaciones(esc, c);
                Map<Integer, List<Protocolo>> opciones = new LinkedHashMap<>();
                for (int[] cu : cultivos) {
                    List<Protocolo> l = new ArrayList<>();
                    l.add(new Protocolo(0, "(ninguno)"));
                    l.addAll(FlujoEfectivoDAO.listarProtocolos(cu[0], c));
                    opciones.put(cu[0], l);
                }
                return new Object[]{opciones, actual};
            }
        }, r -> {
            @SuppressWarnings("unchecked")
            Map<Integer, List<Protocolo>> opciones = (Map<Integer, List<Protocolo>>) r[0];
            @SuppressWarnings("unchecked")
            Map<Integer, Integer> actual = (Map<Integer, Integer>) r[1];
            if (opciones.isEmpty()) {
                DialogosFX.informar(p.nodo(), "Protocolo por cultivo", "No hay cultivos con melgas pendientes de cosecha.");
                return;
            }
            GridPane g = new GridPane();
            g.setHgap(8);
            g.setVgap(6);
            Map<Integer, ComboBox<Protocolo>> combos = new LinkedHashMap<>();
            int fila = 0;
            for (var e : opciones.entrySet()) {
                ComboBox<Protocolo> cb = new ComboBox<>(FXCollections.observableArrayList(e.getValue()));
                cb.setPrefWidth(320);
                Integer previo = actual.get(e.getKey());
                cb.setValue(e.getValue().stream().filter(x -> previo != null && x.id == previo).findFirst()
                        .orElse(e.getValue().get(0)));
                combos.put(e.getKey(), cb);
                Label l = new Label(p.nombreCultivo(e.getKey()));
                l.getStyleClass().add("etiqueta-campo");
                g.addRow(fila++, l, cb);
            }
            Label nota = new Label("El gasto directo futuro de cada melga sale de la plantilla de su cultivo (salvo que "
                    + "el lote tenga la suya).");
            nota.getStyleClass().add("text-muted");
            nota.setWrapText(true);
            DialogosFX.formulario(p.nodo(), "Protocolo por cultivo", new VBox(10, g, nota), "Guardar",
                    new SimpleBooleanProperty(true), () -> {
                        Map<Integer, Integer> asig = new LinkedHashMap<>();
                        combos.forEach((idC, cb) -> asig.put(idC, cb.getValue() == null ? 0 : cb.getValue().id));
                        p.ejecutar(() -> {
                            try (Connection c = ProveedorConexion.POOL.abrir()) {
                                FlujoEfectivoDAO.guardarAsignaciones(esc, asig, c);
                            }
                            return 0;
                        }, x -> p.protocolosAsignados(), "guardar los protocolos");
                    }, null, 520);
        }, "leer los protocolos");
    }

    /** Alta de un concepto del catálogo de otros movimientos. */
    static void conceptoNuevo(FlujoPantalla p) {
        TextField nombre = new TextField();
        FormatosFX.aplicar(nombre, FormatosFX.texto(80, false));
        ComboBox<String> tipo = new ComboBox<>(FXCollections.observableArrayList("GASTO", "INGRESO"));
        tipo.setValue("GASTO");
        TextField categoria = new TextField();
        FormatosFX.aplicar(categoria, FormatosFX.texto(60, false));
        GridPane g = new GridPane();
        g.setHgap(8);
        g.setVgap(6);
        g.addRow(0, etiqueta("Nombre *"), nombre);
        g.addRow(1, etiqueta("Tipo"), tipo);
        g.addRow(2, etiqueta("Categoría"), categoria);
        var valido = Bindings.createBooleanBinding(() -> nombre.getText() != null && !nombre.getText().isBlank(),
                nombre.textProperty());
        DialogosFX.formulario(p.nodo(), "Concepto nuevo", g, "Crear", valido, () -> {
            Concepto c = new Concepto();
            c.nombre = nombre.getText().trim();
            c.tipo = tipo.getValue();
            c.categoria = categoria.getText() == null ? "" : categoria.getText().trim();
            p.ejecutar(() -> {
                try (Connection cn = ProveedorConexion.POOL.abrir()) {
                    c.id = FlujoEfectivoDAO.guardarConcepto(c, cn);
                }
                return c;
            }, p::recargarConceptos, "crear el concepto");
        });
    }

    private static Label etiqueta(String t) {
        Label l = new Label(t);
        l.getStyleClass().add("etiqueta-campo");
        return l;
    }

    /** Melgas activas no cosechadas que no entran al flujo por no tener con qué proyectar su cosecha. */
    static void melgasSinProyeccion(FlujoPantalla p) {
        int cultivo = p.idCultivo();
        p.ejecutar(() -> {
            try (Connection c = ProveedorConexion.POOL.abrir()) {
                return FlujoEfectivoDAO.melgasSinProyeccion(cultivo, c);
            }
        }, l -> {
            if (l.isEmpty()) {
                DialogosFX.informar(p.nodo(), "Melgas sin proyección", "Todas las melgas pendientes tienen fecha de "
                        + "cosecha proyectada.");
                return;
            }
            TablaFX<MelgaRevision> t = new TablaFX<>();
            t.columnaTexto("Lote", r -> "(" + r.idLote + ") " + (r.nombreLote == null ? "" : r.nombreLote));
            t.columnaTexto("Melga", r -> "(" + r.idMelga + ") " + (r.melga == null ? "" : r.melga));
            t.columnaTexto("Siembra", r -> f(r.fechaSiembra));
            t.columnaTexto("Inducción melga", r -> f(r.indMelga));
            t.columnaTexto("Cosecha obj. melga", r -> f(r.cosMelga));
            t.columnaTexto("Inducción lote", r -> f(r.indLote));
            t.columnaTexto("Ciclo lote (días)", r -> r.cicloLote == null ? "" : String.valueOf(r.cicloLote));
            t.columnaTexto("Cosecha obj. lote", r -> f(r.cosLote));
            t.setDatos(l);
            t.setPrefHeight(360);
            Label nota = new Label(l.size() + " melga(s) activas y no cosechadas sin fecha de cosecha proyectable. "
                    + "Corrija en Lotes la inducción de la melga o del lote, el ciclo o la cosecha objetivo.");
            nota.setWrapText(true);
            DialogosFX.formulario(p.nodo(), "Melgas sin proyección", new VBox(8, nota, t), "Cerrar",
                    new SimpleBooleanProperty(true), () -> { }, null, 980);
        }, "revisar las melgas");
    }

    private static String f(LocalDate d) {
        return d == null ? "" : d.format(FlujoPantalla.FECHA);
    }
}
