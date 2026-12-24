package mx.sicra.core.tren;

/**
 * Cómo se nombra y qué tan grave es la alerta de una melga en el Tren: un solo lugar para la pantalla, los reportes
 * (RP-125/126) y la IA. Rojo = el objetivo o la cosecha ya no se cumplen; ámbar = aviso que aún se puede manejar.
 */
public final class AlertaTren {

    public static final String EN_RANGO = "EN RANGO";

    public enum Gravedad { NINGUNA, AVISO, RIESGO }

    private AlertaTren() {
    }

    /** Rótulo corto en mayúsculas (columna «Estado»); {@link #EN_RANGO} sin alerta. */
    public static String rotulo(String tipoAlerta, String etapa) {
        if (tipoAlerta == null) {
            return EN_RANGO;
        }
        return switch (tipoAlerta) {
            case "INVIABLE" -> "OBJETIVO INVIABLE";
            case "AGRESIVO" -> "OBJETIVO AGRESIVO";
            case "BIOLOGICO" -> "RETRASO BIOLÓGICO";
            case "AMBOS" -> "OBJETIVO + BIOLÓGICO";
            case "OBJETIVO" -> "PROXIMA_COSECHA".equals(etapa) ? "COSECHA RETRASADA" : "OBJETIVO EN RIESGO";
            default -> "RETRASADA";
        };
    }

    public static Gravedad gravedad(String tipoAlerta) {
        if (tipoAlerta == null) {
            return Gravedad.NINGUNA;
        }
        return "BIOLOGICO".equals(tipoAlerta) || "AGRESIVO".equals(tipoAlerta) ? Gravedad.AVISO : Gravedad.RIESGO;
    }

    /** Qué significa la alerta, para el detalle de la ficha; null sin alerta. */
    public static String explicacion(String tipoAlerta, String etapa) {
        if (tipoAlerta == null) {
            return null;
        }
        return switch (tipoAlerta) {
            case "INVIABLE" -> "Inducción objetivo inviable: exige inducir antes del mínimo biológico (no se alcanza "
                    + "con ningún manejo desde su fecha de siembra). Revisar la cosecha objetivo.";
            case "AGRESIVO" -> "Objetivo agresivo: alcanzable solo acelerando el ciclo (planta grande + nutrición); "
                    + "la inducción tendría que hacerse antes del rango normal.";
            case "BIOLOGICO" -> "Retraso biológico: se pasó de su ventana natural de inducción sin inducir.";
            case "AMBOS" -> "Objetivo en riesgo y retraso biológico: ya no llega a tiempo a la inducción objetivo y "
                    + "se pasó de la ventana de inducción.";
            case "OBJETIVO" -> "PROXIMA_COSECHA".equals(etapa)
                    ? "Retraso de cosecha: ya pasó su fecha de cosecha (derivada de la inducción objetivo)."
                    : "Objetivo en riesgo: ya no alcanza a tiempo su inducción objetivo (debió inducirse antes).";
            default -> "Requiere atención: va retrasada respecto a lo esperado para su etapa.";
        };
    }
}
