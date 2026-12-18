package mx.sicra.fx.base;

import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import javafx.concurrent.Task;

/**
 * Ejecuta trabajo lento (consultas a la base, cálculos, archivos) FUERA del hilo de JavaFX y entrega el
 * resultado de vuelta en el hilo de JavaFX. Regla de SiCRA-FX: ningún controlador consulta la base en el
 * hilo de la pantalla.
 *
 * <pre>{@code
 * TareaFX.ejecutar(() -> servicio.cargarLotes(idEmpresa),
 *         lotes -> tabla.getItems().setAll(lotes),
 *         error -> DialogosFX.error("No se pudieron cargar los lotes", error));
 * }</pre>
 */
public final class TareaFX {

    private static final ExecutorService HILOS = Executors.newCachedThreadPool(r -> {
        Thread t = new Thread(r, "sicra-fx-tarea");
        t.setDaemon(true);
        return t;
    });

    private TareaFX() {
    }

    /**
     * @param trabajo     se ejecuta en un hilo de fondo
     * @param alTerminar  recibe el resultado, en el hilo de JavaFX
     * @param alFallar    recibe el error, en el hilo de JavaFX
     */
    public static <T> Task<T> ejecutar(Callable<T> trabajo, Consumer<T> alTerminar, Consumer<Throwable> alFallar) {
        Task<T> tarea = new Task<>() {
            @Override
            protected T call() throws Exception {
                return trabajo.call();
            }
        };
        tarea.setOnSucceeded(e -> alTerminar.accept(tarea.getValue()));
        tarea.setOnFailed(e -> alFallar.accept(tarea.getException()));
        HILOS.execute(tarea);
        return tarea;
    }
}
