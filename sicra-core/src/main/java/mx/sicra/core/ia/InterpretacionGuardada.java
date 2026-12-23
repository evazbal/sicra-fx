package mx.sicra.core.ia;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/** Una interpretación de IA del historial ({@code bio_interpretacion_analisis}). */
public record InterpretacionGuardada(int id, LocalDateTime fecha, String modelo, String informeBase, String texto,
        String promptClave, Integer promptVersion) {

    public static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    public InterpretacionGuardada {
        modelo = modelo == null ? "" : modelo;
        informeBase = informeBase == null ? "" : informeBase;
        texto = texto == null ? "" : texto;
    }

    /** Renglón del historial: «23/12/2026 10:15  (modelo) · prompt foliar_dop v2». */
    public String etiqueta() {
        return (fecha == null ? "" : FECHA.format(fecha)) + "  (" + modelo + ")" + etiquetaPrompt();
    }

    /** Sufijo con el prompt usado; vacío si la interpretación es anterior a V164 (no se registró). */
    public String etiquetaPrompt() {
        if (promptClave == null || promptClave.isEmpty()) {
            return "";
        }
        int v = promptVersion == null ? 0 : promptVersion;
        return " · prompt " + promptClave + (v > 0 ? " v" + v : " (predeterminado)");
    }

    /** ¿El texto (en pantalla) es exactamente esta interpretación? */
    public boolean corresponde(String textoEnPantalla) {
        return TextoIA.mismoTexto(textoEnPantalla, texto);
    }
}
