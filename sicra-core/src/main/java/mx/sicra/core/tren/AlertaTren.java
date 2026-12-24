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
}
