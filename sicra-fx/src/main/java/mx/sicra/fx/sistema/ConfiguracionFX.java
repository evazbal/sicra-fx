package mx.sicra.fx.sistema;

import java.awt.Window;
import java.io.File;
import java.util.List;
import javafx.geometry.HPos;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.control.TextFormatter;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.DirectoryChooser;
import mx.sicra.core.config.ConfigSiCRA;
import mx.sicra.core.config.DatosInstalacion;
import mx.sicra.fx.base.ArranqueFX;
import mx.sicra.fx.base.TareaFX;
import mx.sicra.fx.base.VentanaFX;
import mx.sicra.fx.componentes.DialogosFX;
import mx.sicra.fx.tema.TemaFX;
import mx.sicra.fx.tema.TemaVisual;
import org.kordamp.ikonli.javafx.FontIcon;

/**
 * «Configuración de la aplicación» en JavaFX (sustituye a interfaces.Configuracion; esa queda de respaldo): lo que
 * esta instalación guarda en {@code config.conf} — servidor de base de datos, carpetas de respaldos, reportes, fichas
 * técnicas, PDF e imágenes de fondo, correo de respaldos y licencia — y la activación del dispositivo. Modal: vuelve
 * al cerrarse, para que quien la abrió revise si cambió el servidor.
 */
public final class ConfiguracionFX {

    /** Lo que pone SiCRA: activar este equipo con la licencia (API de licencias). Corre fuera del hilo de JavaFX. */
    public interface Anfitrion {
        Activacion activarDispositivo(String licencia) throws Exception;
    }

    /** Resultado de activar: {@code activado} si el servidor registró el equipo; el mensaje se muestra tal cual. */
    public record Activacion(boolean activado, String mensaje) {
    }

    private ConfiguracionFX() {
    }

    /** Muestra la pantalla y espera a que se cierre. Desde el hilo de Swing. */
    public static void abrirYEsperar(Window duenio, TemaVisual tema, Anfitrion anfitrion) {
        ArranqueFX.asegurar();
        ArranqueFX.enFX(() -> TemaFX.aplicar(tema));
        new VentanaFX(duenio, "Configuración de la aplicación · SiCRA", true).temaAyuda("Configuracion")
                .mostrarYEsperar(() -> new Pantalla(ConfigSiCRA.predeterminada(), anfitrion).raiz);
    }

    /** Para pruebas: la raíz sobre otro archivo. */
    static Parent paraPrueba(ConfigSiCRA config, Anfitrion anfitrion) {
        return new Pantalla(config, anfitrion).raiz;
    }

    private static final class Pantalla {

        final BorderPane raiz = new BorderPane();
        final ConfigSiCRA config;
        final Anfitrion anfitrion;
        final TextField txtRazon = new TextField();
        final TextField txtHost = new TextField();
        final TextField txtRespaldos = new TextField();
        final TextField txtCorreo = new TextField();
        final TextField txtReportes = new TextField();
        final TextField txtFichas = new TextField();
        final TextField txtPdf = new TextField();
        final TextField txtImagenes = new TextField();
        final TextField txtLicencia = new TextField();
        final Label lblFaltan = new Label();

        Pantalla(ConfigSiCRA config, Anfitrion anfitrion) {
            this.config = config;
            this.anfitrion = anfitrion;
            construir();
            cargar(DatosInstalacion.de(config));
        }

        private void construir() {
            FontIcon icono = new FontIcon("mdi2c-cog-outline");
            icono.setIconSize(26);
            icono.getStyleClass().add("icono-titulo");
            Label titulo = new Label("Configuración de la aplicación");
            titulo.getStyleClass().add("title-3");
            Label sub = new Label("Lo que este equipo guarda en config.conf: servidor, carpetas, respaldos y licencia.");
            sub.getStyleClass().add("text-muted");
            HBox cabeza = new HBox(10, icono, new VBox(titulo, sub));
            cabeza.setAlignment(Pos.CENTER_LEFT);
            BorderPane.setMargin(cabeza, new Insets(0, 0, 12, 0));
            raiz.setTop(cabeza);

            mayusculas(txtRazon, 0);
            mayusculas(txtLicencia, DatosInstalacion.LARGO_LICENCIA);
            txtHost.setPromptText("127.0.0.1 o el nombre/IP del servidor");
            txtCorreo.setPromptText("uno o varios correos separados por coma");
            txtLicencia.setPromptText("XXXX-XXXX-XXXX-XXXX");

            GridPane g = new GridPane();
            g.setHgap(8);
            g.setVgap(8);
            ColumnConstraints c0 = new ColumnConstraints();
            c0.setHalignment(HPos.RIGHT);
            ColumnConstraints c1 = new ColumnConstraints();
            c1.setHgrow(Priority.ALWAYS);
            g.getColumnConstraints().addAll(c0, c1);
            int f = 0;
            f = seccion(g, f, "Empresa y servidor");
            f = fila(g, f, "Razón social", txtRazon, null);
            f = fila(g, f, "IP del servidor *", txtHost, null);
            f = seccion(g, f, "Carpetas");
            f = fila(g, f, "Respaldos *", txtRespaldos, "Carpeta donde se guardan los respaldos de la base de datos");
            f = fila(g, f, "Reportes *", txtReportes, "Carpeta de los reportes (.jasper)");
            f = fila(g, f, "Fichas técnicas *", txtFichas, "Carpeta de las fichas técnicas de los insumos");
            f = fila(g, f, "PDF", txtPdf, "Carpeta donde se guardan los PDF generados");
            f = fila(g, f, "Imágenes de fondo", txtImagenes,
                    "Carpeta con las fotos de fondo del Dashboard (usuarios no administradores)");
            f = seccion(g, f, "Respaldos y licencia");
            f = fila(g, f, "Correo de respaldos *", txtCorreo, null);
            Button bActivar = new Button("Activar dispositivo", new FontIcon("mdi2k-key-outline"));
            bActivar.setTooltip(new Tooltip("Registra este equipo con la licencia en el servidor de licencias"));
            bActivar.setOnAction(e -> activar(bActivar));
            HBox lic = new HBox(8, txtLicencia, bActivar);
            HBox.setHgrow(txtLicencia, Priority.ALWAYS);
            g.add(new Label("Licencia *"), 0, f);
            g.add(lic, 1, f);
            raiz.setCenter(g);

            for (TextField t : List.of(txtRazon, txtHost, txtRespaldos, txtCorreo, txtReportes, txtFichas, txtPdf,
                    txtImagenes, txtLicencia)) {
                t.textProperty().addListener((o, a, b) -> revisar());
            }
            lblFaltan.getStyleClass().add("text-muted");
            lblFaltan.setWrapText(true);
            Button bGuardar = new Button("Guardar", new FontIcon("mdi2c-content-save-outline"));
            bGuardar.getStyleClass().add("accent");
            bGuardar.setDefaultButton(true);
            bGuardar.setOnAction(e -> guardar());
            Button bCerrar = new Button("Cerrar");
            bCerrar.setCancelButton(true);
            bCerrar.setOnAction(e -> VentanaFX.cerrarVentanaDe(raiz));
            bGuardar.setMinWidth(Region.USE_PREF_SIZE);
            bCerrar.setMinWidth(Region.USE_PREF_SIZE);
            lblFaltan.setMaxWidth(Double.MAX_VALUE);
            HBox.setHgrow(lblFaltan, Priority.ALWAYS);
            HBox pie = new HBox(8, lblFaltan, bCerrar, bGuardar);
            pie.setAlignment(Pos.CENTER_LEFT);
            BorderPane.setMargin(pie, new Insets(14, 0, 0, 0));
            raiz.setBottom(pie);
            raiz.setPadding(new Insets(14, 16, 14, 16));
            raiz.setPrefWidth(720);

            if (!config.disponible()) {
                Label aviso = new Label("No se encontró config.conf en la carpeta de SiCRA: se creará al guardar.");
                aviso.getStyleClass().add(atlantafx.base.theme.Styles.WARNING);
                VBox arriba = new VBox(8, cabeza, aviso);
                BorderPane.setMargin(arriba, new Insets(0, 0, 12, 0));
                raiz.setTop(arriba);
            }
        }

        private int seccion(GridPane g, int f, String texto) {
            Label l = new Label(texto);
            l.getStyleClass().add("title-4");
            GridPane.setMargin(l, new Insets(f == 0 ? 0 : 8, 0, 0, 0));
            GridPane.setHalignment(l, HPos.LEFT);
            g.add(l, 0, f, 2, 1);
            return f + 1;
        }

        /** Fila con etiqueta y campo; si {@code ayudaCarpeta} no es null, con botón para elegir la carpeta. */
        private int fila(GridPane g, int f, String etiqueta, TextField campo, String ayudaCarpeta) {
            g.add(new Label(etiqueta), 0, f);
            if (ayudaCarpeta == null) {
                g.add(campo, 1, f);
            } else {
                campo.setTooltip(new Tooltip(ayudaCarpeta));
                Button b = new Button(null, new FontIcon("mdi2f-folder-open-outline"));
                b.setTooltip(new Tooltip("Elegir carpeta"));
                b.setOnAction(e -> elegirCarpeta(campo, etiqueta));
                HBox h = new HBox(6, campo, b);
                HBox.setHgrow(campo, Priority.ALWAYS);
                g.add(h, 1, f);
            }
            return f + 1;
        }

        private static void mayusculas(TextField t, int largoMaximo) {
            t.setTextFormatter(new TextFormatter<String>(c -> {
                c.setText(c.getText().toUpperCase());
                return largoMaximo > 0 && c.getControlNewText().length() > largoMaximo ? null : c;
            }));
        }

        private void elegirCarpeta(TextField campo, String etiqueta) {
            DirectoryChooser dc = new DirectoryChooser();
            dc.setTitle("Carpeta: " + etiqueta.replace(" *", ""));
            File actual = new File(campo.getText().trim());
            if (actual.isDirectory()) {
                dc.setInitialDirectory(actual);
            }
            File f = dc.showDialog(raiz.getScene().getWindow());
            if (f != null) {
                campo.setText(DatosInstalacion.carpeta(f.getAbsolutePath(), File.separator));
            }
        }

        private void cargar(DatosInstalacion d) {
            txtRazon.setText(d.razonSocial());
            txtHost.setText(d.hostBD());
            txtRespaldos.setText(d.dirRespaldos());
            txtCorreo.setText(d.correoRespaldo());
            txtReportes.setText(d.dirReportes());
            txtFichas.setText(d.dirFichasTecnicas());
            txtPdf.setText(d.dirPdf());
            txtImagenes.setText(d.dirImagenesFondo());
            txtLicencia.setText(d.licencia());
            revisar();
        }

        private DatosInstalacion leer() {
            return new DatosInstalacion(txtRazon.getText(), txtHost.getText(), txtRespaldos.getText(),
                    txtCorreo.getText(), txtReportes.getText(), txtFichas.getText(), txtPdf.getText(),
                    txtImagenes.getText(), txtLicencia.getText());
        }

        private void revisar() {
            List<String> f = leer().faltantes();
            lblFaltan.setText(f.isEmpty() ? "" : "Falta " + String.join(", ", f) + ".");
        }

        private void guardar() {
            DatosInstalacion d = leer();
            List<String> f = d.faltantes();
            if (!f.isEmpty()) {
                DialogosFX.avisar(raiz, "Configuración", "Indique " + String.join(", ", f) + ".");
                return;
            }
            try {
                config.guardar(d.comoClaves());
                DialogosFX.notificar(raiz, "Configuración guardada");
            } catch (Exception ex) {
                DialogosFX.fallo(raiz, "guardar config.conf", ex);
            }
        }

        private void activar(Button boton) {
            String licencia = txtLicencia.getText().trim();
            if (licencia.isEmpty()) {
                DialogosFX.avisar(raiz, "Activar dispositivo", "Indique el número de licencia.");
                return;
            }
            if (anfitrion == null) {
                return;
            }
            boton.setDisable(true);
            TareaFX.ejecutar(() -> anfitrion.activarDispositivo(licencia), r -> {
                boton.setDisable(false);
                String msg = r.mensaje();
                if (r.activado()) {
                    // La licencia activada queda también en config.conf (el Dashboard la lee al arrancar): así no
                    // depende de pulsar Guardar después.
                    try {
                        config.guardar(java.util.Map.of("licencia", new DatosInstalacion("", "", "", "", "", "", "",
                                "", licencia).licencia()));
                        msg += "\n\nLa licencia quedó guardada en la configuración de este equipo.";
                    } catch (Exception ex) {
                        msg += "\n\nNo se pudo guardar la licencia en config.conf: " + ex.getMessage()
                                + ". Pulse Guardar.";
                    }
                }
                DialogosFX.informar(raiz, "Activar dispositivo", msg);
            }, err -> {
                boton.setDisable(false);
                DialogosFX.fallo(raiz, "activar el dispositivo", err);
            });
        }
    }
}
