package mx.sicra.core.ia;

import java.sql.SQLException;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import mx.sicra.core.servicio.ErrorNegocio;

/**
 * Reglas de la interpretación de IA, iguales para suelo, foliar, alertas y aplicación: historial, guardado con la
 * hora de la aplicación (no la del servidor de BD, que corre en UTC), aviso de interpretación repetida y qué
 * interpretación guardada corresponde al texto en pantalla (solo esa se puede verificar).
 */
public class InterpretacionesServicio {

    private final InterpretacionesRepositorio repo;
    private final Clock reloj;

    public InterpretacionesServicio() {
        this(new InterpretacionesDAO(), Clock.systemDefaultZone());
    }

    public InterpretacionesServicio(InterpretacionesRepositorio repo, Clock reloj) {
        this.repo = repo;
        this.reloj = reloj;
    }

    public List<InterpretacionGuardada> historial(TipoInterpretacion tipo, int idAnalisis) throws SQLException {
        return repo.historial(tipo, idAnalisis);
    }

    /** Guarda la respuesta de la IA y la devuelve con su id y fecha. */
    public InterpretacionGuardada guardar(TipoInterpretacion tipo, int idAnalisis, String modelo, String informeBase,
            String texto, String promptClave, Integer promptVersion) throws SQLException {
        if (texto == null || texto.isBlank()) {
            throw new ErrorNegocio("La IA no devolvió texto: no hay interpretación que guardar.");
        }
        LocalDateTime ahora = LocalDateTime.now(reloj).withNano(0);
        InterpretacionGuardada n = new InterpretacionGuardada(0, ahora, modelo, informeBase, texto, promptClave,
                promptVersion);
        int id = repo.guardar(tipo, idAnalisis, n);
        return new InterpretacionGuardada(id, ahora, n.modelo(), n.informeBase(), n.texto(), promptClave,
                promptVersion);
    }

    /** Antes de generar: ¿hay diagnóstico que interpretar? */
    public static void exigirDiagnostico(String informeBase) {
        if (informeBase == null || informeBase.isBlank()) {
            throw new ErrorNegocio("No hay un diagnóstico base para interpretar.");
        }
    }

    /**
     * Si la última interpretación es del MISMO diagnóstico, el aviso a confirmar antes de gastar otra llamada a la
     * IA (distinto si cambia el modelo); vacío si el diagnóstico cambió o no hay historial.
     */
    public static Optional<String> avisoRepetida(List<InterpretacionGuardada> historial, String informeBase,
            String modeloActual) {
        if (historial == null || historial.isEmpty() || informeBase == null) {
            return Optional.empty();
        }
        InterpretacionGuardada u = historial.get(0);
        if (!informeBase.equals(u.informeBase())) {
            return Optional.empty();
        }
        String fecha = u.fecha() == null ? "" : InterpretacionGuardada.FECHA.format(u.fecha());
        String modelo = modeloActual == null ? "" : modeloActual;
        return Optional.of(modelo.equals(u.modelo())
                ? "Ya existe una interpretación de IA para este mismo diagnóstico con el modelo " + u.modelo()
                        + ", generada el " + fecha + ".\n"
                        + "Generar una nueva consumirá créditos de la API sin que el diagnóstico haya cambiado.\n"
                        + "¿Generar de todas formas?"
                : "Ya existe una interpretación de este diagnóstico (" + fecha + ", modelo " + u.modelo()
                        + ").\nVas a generarla ahora con el modelo " + modelo + ".\n¿Continuar?");
    }

    /**
     * Id de la interpretación guardada que está en pantalla; 0 si el texto es un borrador, un aviso o una edición a
     * mano. Solo con id &gt; 0 se puede verificar (el veredicto se cuelga de esa interpretación).
     */
    public static int idEnPantalla(InterpretacionGuardada seleccionada, String textoEnPantalla) {
        return seleccionada != null && seleccionada.id() > 0 && seleccionada.corresponde(textoEnPantalla)
                ? seleccionada.id() : 0;
    }
}
