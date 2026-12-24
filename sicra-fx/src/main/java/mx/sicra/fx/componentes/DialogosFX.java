package mx.sicra.fx.componentes;

import atlantafx.base.controls.ModalPane;
import atlantafx.base.theme.Styles;
import java.util.Optional;
import javafx.animation.FadeTransition;
import javafx.animation.PauseTransition;
import javafx.animation.SequentialTransition;
import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Label;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.util.Duration;
import mx.sicra.core.servicio.ErrorNegocio;
import org.kordamp.ikonli.javafx.FontIcon;

/**
 * Diálogos de SiCRA-FX, dibujados DENTRO de la pantalla (capa {@link ModalPane} de {@link RaizFX}).
 * Todos son asíncronos: no bloquean; lo que sigue a "Aceptar" va en el {@code Runnable}. Enter = botón
 * principal, Esc = cancelar/cerrar. Llamar en el hilo de JavaFX.
 *
 * <pre>
 * DialogosFX.confirmar(tabla, "Borrar ciclo", "¿Borrar el ciclo 2025-2027?", "Borrar", true, this::borrar);
 * DialogosFX.fallo(tabla, "guardar el ciclo", error);   // ErrorNegocio = aviso; otro = error técnico
 * DialogosFX.notificar(tabla, "Ciclo guardado");        // aviso breve que desaparece solo
 * </pre>
 */
public final class DialogosFX {

    private static final double ANCHO_MENSAJE = 400;

    private DialogosFX() {
    }

    public static void informar(Node ref, String titulo, String mensaje) {
        mostrar(ref, "informar", "mdi2i-information-outline", titulo, mensaje, null, null, false, null, null);
    }

    public static void avisar(Node ref, String titulo, String mensaje) {
        mostrar(ref, "avisar", "mdi2a-alert-outline", titulo, mensaje, null, null, false, null, null);
    }

    /** Error técnico: el mensaje para el usuario y, en tenue, el detalle (p. ej. el de la excepción). */
    public static void error(Node ref, String titulo, String mensaje, String detalle) {
        mostrar(ref, "error", "mdi2a-alert-circle-outline", titulo, mensaje, detalle, null, false, null, null);
    }

    /**
     * Una operación falló. Si es una regla del negocio ({@link ErrorNegocio}) se muestra como aviso con su
     * mensaje tal cual; cualquier otra cosa, como error técnico.
     *
     * @param accion lo que se intentaba, en infinitivo: "guardar el ciclo"
     */
    public static void fallo(Node ref, String accion, Throwable t) {
        Throwable causa = (t.getCause() != null && !(t instanceof ErrorNegocio)) ? t.getCause() : t;
        if (t instanceof ErrorNegocio || causa instanceof ErrorNegocio) {
            avisar(ref, "No se pudo " + accion, causa.getMessage());
        } else {
            error(ref, "No se pudo " + accion,
                    "Ocurrió un problema técnico. Si se repite, avise a soporte.", String.valueOf(causa.getMessage()));
        }
    }

    /**
     * Pide confirmación; solo si acepta se ejecuta {@code alAceptar}.
     *
     * @param peligroso el botón principal en rojo (borrar, descartar)
     */
    public static void confirmar(Node ref, String titulo, String mensaje, String textoAceptar, boolean peligroso,
            Runnable alAceptar) {
        confirmar(ref, titulo, mensaje, textoAceptar, peligroso, alAceptar, null);
    }

    /**
     * Como {@link #confirmar(Node, String, String, String, boolean, Runnable)}, y si NO acepta (Cancelar o Esc)
     * se ejecuta {@code alCancelar} (p. ej. regresar algo que el usuario movió).
     */
    public static void confirmar(Node ref, String titulo, String mensaje, String textoAceptar, boolean peligroso,
            Runnable alAceptar, Runnable alCancelar) {
        mostrar(ref, "confirmar", "mdi2h-help-circle-outline", titulo, mensaje, null, textoAceptar, peligroso,
                alAceptar, alCancelar);
    }

    /**
     * Pregunta con tres salidas: Cancelar, {@code textoAlterno} y {@code textoAceptar} (el principal, con Enter).
     * P. ej. «Guardar y continuar» / «Continuar con lo guardado» / Cancelar. Sin la capa de diálogos, solo ofrece
     * el principal.
     */
    public static void elegir(Node ref, String titulo, String mensaje, String textoAceptar, Runnable alAceptar,
            String textoAlterno, Runnable alAlterno) {
        mostrar(ref, "confirmar", "mdi2h-help-circle-outline", titulo, mensaje, null, textoAceptar, false,
                alAceptar, null, textoAlterno, alAlterno);
    }

    /**
     * Dos salidas sin botón Cancelar: {@code textoAceptar} (el principal, con Enter) y {@code textoAlterno} (en rojo si
     * {@code alternoPeligroso}). Esc no elige ninguna y ejecuta {@code alEsc} (p. ej. regresar la selección). Para
     * «Cambios sin guardar»: Guardar / Descartar.
     */
    public static void decidir(Node ref, String titulo, String mensaje, String textoAceptar, Runnable alAceptar,
            String textoAlterno, boolean alternoPeligroso, Runnable alAlterno, Runnable alEsc) {
        mostrar(ref, "confirmar", "mdi2h-help-circle-outline", titulo, mensaje, null, textoAceptar, false,
                alAceptar, alEsc, textoAlterno, alAlterno, false, alternoPeligroso);
    }

    /**
     * Formulario dentro de la pantalla (p. ej. el alta rápida desde un selector): título, los campos que se
     * pasen y Cancelar / {@code textoAceptar}. El botón principal se habilita con {@code puedeAceptar}; al
     * pulsarlo (o Enter) se cierra el diálogo y se ejecuta {@code alAceptar}. Esc cancela.
     */
    public static void formulario(Node ref, String titulo, Node campos, String textoAceptar,
            javafx.beans.value.ObservableBooleanValue puedeAceptar, Runnable alAceptar) {
        formulario(ref, titulo, campos, textoAceptar, puedeAceptar, alAceptar, null, 420);
    }

    /**
     * Como {@link #formulario(Node, String, Node, String, javafx.beans.value.ObservableBooleanValue, Runnable)}, con
     * su ancho y, si NO acepta (Cancelar o Esc), {@code alCancelar}.
     */
    public static void formulario(Node ref, String titulo, Node campos, String textoAceptar,
            javafx.beans.value.ObservableBooleanValue puedeAceptar, Runnable alAceptar, Runnable alCancelar,
            double ancho) {
        Optional<RaizFX> raiz = RaizFX.de(ref);
        if (raiz.isEmpty()) {
            throw new IllegalStateException("DialogosFX.formulario requiere una pantalla con RaizFX");
        }
        ModalPane modal = raiz.get().modal();
        Runnable cerrar = () -> cerrar(modal);
        Label lblTitulo = new Label(titulo);
        lblTitulo.getStyleClass().add("titulo");
        Button cancelar = new Button("Cancelar");
        Runnable cancelado = () -> {
            cerrar.run();
            if (alCancelar != null) {
                alCancelar.run();
            }
        };
        cancelar.setOnAction(e -> cancelado.run());
        Button principal = new Button(textoAceptar);
        principal.getStyleClass().add(Styles.ACCENT);
        principal.disableProperty().bind(javafx.beans.binding.Bindings.createBooleanBinding(
                () -> !puedeAceptar.get(), puedeAceptar));
        principal.setOnAction(e -> { cerrar.run(); alAceptar.run(); });
        HBox botones = new HBox(8, cancelar, principal);
        botones.setAlignment(Pos.CENTER_RIGHT);
        VBox caja = new VBox(lblTitulo, campos, botones);
        caja.getStyleClass().addAll("dialogo-sicra", "formulario");
        caja.setPrefWidth(ancho);
        caja.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
        caja.addEventFilter(javafx.scene.input.KeyEvent.KEY_PRESSED, e -> {
            if (e.getCode() == KeyCode.ESCAPE) {
                cancelado.run();
                e.consume();
            } else if (e.getCode() == KeyCode.ENTER && !(e.getTarget() instanceof javafx.scene.control.ComboBox)) {
                principal.fire();   // fire() no hace nada si está deshabilitado
                e.consume();
            }
        });
        mostrarEn(modal, caja, null);
    }

    /** Aviso breve (esquina superior derecha) que desaparece solo, p. ej. "Ciclo guardado". */
    public static void notificar(Node ref, String mensaje) {
        Optional<RaizFX> raiz = RaizFX.de(ref);
        if (raiz.isEmpty()) {
            return; // sin capa de avisos: no es necesario molestar con una ventana
        }
        Label texto = new Label(mensaje);
        texto.setWrapText(true);
        texto.setMaxWidth(320);
        HBox aviso = new HBox(new FontIcon("mdi2c-check-circle-outline"), texto);
        aviso.getStyleClass().add("aviso-sicra");
        aviso.setAlignment(Pos.CENTER_LEFT);
        aviso.setMaxWidth(Region.USE_PREF_SIZE);
        raiz.get().avisos().getChildren().add(aviso);
        FadeTransition salida = new FadeTransition(Duration.millis(400), aviso);
        salida.setToValue(0);
        SequentialTransition vida = new SequentialTransition(new PauseTransition(Duration.seconds(3)), salida);
        vida.setOnFinished(e -> raiz.get().avisos().getChildren().remove(aviso));
        aviso.setOnMouseClicked(e -> { vida.stop(); raiz.get().avisos().getChildren().remove(aviso); });
        vida.play();
    }

    // ------------------------------------------------------------------ construcción

    private static void mostrar(Node ref, String tipo, String icono, String titulo, String mensaje, String detalle,
            String textoAceptar, boolean peligroso, Runnable alAceptar, Runnable alCancelar) {
        mostrar(ref, tipo, icono, titulo, mensaje, detalle, textoAceptar, peligroso, alAceptar, alCancelar, null, null);
    }

    private static void mostrar(Node ref, String tipo, String icono, String titulo, String mensaje, String detalle,
            String textoAceptar, boolean peligroso, Runnable alAceptar, Runnable alCancelar, String textoAlterno,
            Runnable alAlterno) {
        mostrar(ref, tipo, icono, titulo, mensaje, detalle, textoAceptar, peligroso, alAceptar, alCancelar,
                textoAlterno, alAlterno, true, false);
    }

    private static void mostrar(Node ref, String tipo, String icono, String titulo, String mensaje, String detalle,
            String textoAceptar, boolean peligroso, Runnable alAceptar, Runnable alCancelar, String textoAlterno,
            Runnable alAlterno, boolean conCancelar, boolean alternoPeligroso) {
        Optional<RaizFX> raiz = RaizFX.de(ref);
        if (raiz.isEmpty()) {
            alertaDeRespaldo(ref, tipo, titulo, mensaje, detalle, alAceptar, alCancelar);
            return;
        }
        ModalPane modal = raiz.get().modal();

        Label lblTitulo = new Label(titulo);
        lblTitulo.getStyleClass().add("titulo");
        Label lblMensaje = new Label(mensaje);
        lblMensaje.getStyleClass().add("mensaje");
        lblMensaje.setWrapText(true);
        lblMensaje.setMaxWidth(ANCHO_MENSAJE);
        VBox textos = new VBox(6, lblTitulo, lblMensaje);
        if (detalle != null && !detalle.isBlank()) {
            Label lblDetalle = new Label(detalle);
            lblDetalle.getStyleClass().add("detalle");
            lblDetalle.setWrapText(true);
            lblDetalle.setMaxWidth(ANCHO_MENSAJE);
            textos.getChildren().add(lblDetalle);
        }
        FontIcon ico = new FontIcon(icono);
        ico.getStyleClass().add("icono");
        HBox cuerpo = new HBox(14, ico, textos);

        HBox botones = new HBox(8);
        botones.setAlignment(Pos.CENTER_RIGHT);
        Button principal;
        Runnable cerrar = () -> cerrar(modal);
        Runnable cancelarYCerrar = () -> {
            cerrar.run();
            if (alCancelar != null) {
                alCancelar.run();
            }
        };
        if (alAceptar != null) {
            Button cancelar = new Button("Cancelar");
            cancelar.setOnAction(e -> cancelarYCerrar.run());
            principal = new Button(textoAceptar);
            principal.getStyleClass().add(peligroso ? Styles.DANGER : Styles.ACCENT);
            principal.setOnAction(e -> { cerrar.run(); alAceptar.run(); });
            if (conCancelar) {
                botones.getChildren().add(cancelar);
            }
            if (alAlterno != null) {
                Button alterno = new Button(textoAlterno);
                alterno.getStyleClass().add(Styles.BUTTON_OUTLINED);
                if (alternoPeligroso) {
                    alterno.getStyleClass().add(Styles.DANGER);
                }
                alterno.setOnAction(e -> { cerrar.run(); alAlterno.run(); });
                botones.getChildren().add(alterno);
            }
            botones.getChildren().add(principal);
        } else {
            principal = new Button("Aceptar");
            principal.getStyleClass().add(Styles.ACCENT);
            principal.setOnAction(e -> cerrar.run());
            botones.getChildren().add(principal);
        }

        VBox caja = new VBox(cuerpo, botones);
        caja.getStyleClass().addAll("dialogo-sicra", tipo);
        caja.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
        HBox.setHgrow(textos, Priority.ALWAYS);
        caja.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ESCAPE) {
                cancelarYCerrar.run();
                e.consume();
            } else if (e.getCode() == KeyCode.ENTER) {
                principal.fire();
                e.consume();
            }
        });
        mostrarEn(modal, caja, principal);
    }

    private static final String CERRANDO = "sicra.dialogo.cerrando";

    /**
     * Cierra con animación. ModalPane pone {@code display=false} al instante, pero su animación de salida sigue y al
     * terminar oculta la capa, aunque ya muestre otro diálogo; por eso se marca la capa como «cerrando» mientras
     * dura esa animación (ver {@link #mostrarEn}).
     */
    private static void cerrar(ModalPane modal) {
        if (!modal.isDisplay()) {
            return;
        }
        PauseTransition salida = new PauseTransition(ModalPane.DEFAULT_DURATION_OUT.add(Duration.millis(60)));
        java.util.List<Runnable> enEspera = new java.util.ArrayList<>();
        salida.setOnFinished(e -> {
            modal.getProperties().remove(CERRANDO);
            enEspera.forEach(Runnable::run);
        });
        modal.getProperties().put(CERRANDO, enEspera);
        modal.hide(true);
        salida.play();
    }

    /**
     * Muestra {@code caja} en la capa. Si el diálogo anterior aún se está desvaneciendo (p. ej. un aviso que llega a
     * los pocos milisegundos de pulsar «Eliminar»), espera a que termine: mostrado durante la animación de cierre,
     * ésta lo ocultaría al acabar y el usuario no vería nada.
     */
    @SuppressWarnings("unchecked")
    private static void mostrarEn(ModalPane modal, Region caja, Node foco) {
        Object cerrando = modal.getProperties().get(CERRANDO);
        if (cerrando instanceof java.util.List<?> enEspera) {
            ((java.util.List<Runnable>) enEspera).add(() -> mostrarEn(modal, caja, foco));
            return;
        }
        modal.setPersistent(true);   // un clic fuera no lo cierra: hay que elegir
        modal.show(caja);
        if (foco != null) {
            Platform.runLater(foco::requestFocus);
        }
    }

    /** Sin RaizFX (pantalla no estándar): Alert de JavaFX. */
    private static void alertaDeRespaldo(Node ref, String tipo, String titulo, String mensaje, String detalle,
            Runnable alAceptar, Runnable alCancelar) {
        Alert.AlertType t = switch (tipo) {
            case "confirmar" -> Alert.AlertType.CONFIRMATION;
            case "avisar" -> Alert.AlertType.WARNING;
            case "error" -> Alert.AlertType.ERROR;
            default -> Alert.AlertType.INFORMATION;
        };
        Alert a = new Alert(t, detalle == null ? mensaje : mensaje + "\n\n" + detalle);
        a.setHeaderText(titulo);
        if (ref != null && ref.getScene() != null && ref.getScene().getWindow() != null) {
            a.initOwner(ref.getScene().getWindow());
        }
        Optional<ButtonType> r = a.showAndWait();
        if (alAceptar != null && r.isPresent() && r.get() == ButtonType.OK) {
            alAceptar.run();
        } else if (alCancelar != null) {
            alCancelar.run();
        }
    }
}
