package mx.sicra.core.ia.verificacion;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Map;
import mx.sicra.core.ia.TextoIA;

/**
 * Una verificación guardada ({@code ia_verificacion}), leída sin volver a llamar al auditor, con TODA su redacción:
 * la pantalla de la interpretación, la bitácora y los reportes pintan estos mismos textos, así que no pueden decir
 * cosas distintas. Campos públicos a propósito (es el registro que comparten la bitácora y los reportes de SiCRA).
 */
public final class VerificacionGuardada {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    public int id;
    public Date fecha;
    public String tipoCaso = "";
    public int idReferencia;
    /**
     * Id de la interpretación que juzgó ({@code bio_interpretacion_analisis}, {@code bio_interpretacion_ia} o
     * {@code tren_interpretacion_ia}); 0 = el veredicto quedó <b>huérfano</b>.
     */
    public int idInterpretacion;
    public String huella = "";
    /** En la lista ({@code listar}) solo se sabe si hay hallazgos; el JSON viene con {@code obtener}. */
    public boolean tieneHallazgos;
    public String anotacion = "";
    public String backend = "";
    public String modelo = "";
    public String motivo = "";
    public int preguntas;
    public int respuestas;
    public int marcas;
    public String sinRespuesta = "";
    public String hallazgosPayload = "";
    /** JSON por pregunta: tipo, valor, confianza y si quedó marcada. */
    public String detalle = "";
    public int tokensEntrada;
    public int tokensSalida;
    public double costoUsd = -1;
    public double creditosUsd = -1;
    public long milisegundos;
    public int idUsuario;
    /** Nombre de quien la pidió (bitácora); vacío si no se registró. */
    public String usuario = "";

    /** Una línea legible, del mismo tenor que la que se pinta en pantalla y en el PDF del Tren. */
    public String resumen() {
        if ("SIN_VERIFICAR".equals(anotacion)) {
            return "Sin verificación independiente: " + motivo;
        }
        String quien = "TYPESAFE".equals(backend)
                ? "auditor independiente (" + modelo + ")"
                : "el mismo modelo que redactó (" + modelo + ")";
        return "Verificado por " + quien + " · " + respuestas + "/" + preguntas + " respuestas · "
                + marcas + (marcas == 1 ? " observación" : " observaciones")
                + (costoUsd >= 0 ? String.format(" · %.6f USD", costoUsd) : "");
    }

    /** El caso en español, tal como lo lee el usuario en la bitácora. */
    public String casoLegible() {
        return CasoVerificacion.etiquetaDe(tipoCaso);
    }

    /** Cómo quedó: independiente, revisión débil o sin verificar. */
    public String estadoLegible() {
        return RedaccionVerificacion.estadoLegible(anotacion);
    }

    /** A qué interpretación quedó ligado el veredicto; si es huérfano lo dice. */
    public String interpretacionEtiqueta() {
        return idInterpretacion > 0 ? "Interpretación #" + idInterpretacion : "sin ligar a una interpretación";
    }

    /** Hallazgos del lint del texto que recibió el redactor, uno por línea; {@code ""} si no hay o no se lee. */
    public String hallazgosLegible() {
        if (hallazgosPayload == null || hallazgosPayload.isBlank()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        try {
            JsonNode n = MAPPER.readTree(hallazgosPayload);
            if (!n.isArray()) {
                return "";
            }
            for (JsonNode h : n) {
                if (sb.length() > 0) {
                    sb.append(System.lineSeparator());
                }
                sb.append("- ").append(h.path("tipo").asText(""))
                        .append(" · ").append(h.path("gravedad").asText(""))
                        .append(" [").append(h.path("seccion").asText("")).append("] ")
                        .append(h.path("fragmento").asText(""));
            }
        } catch (Exception ex) {
            System.err.println("[IA-verificacion] Los hallazgos guardados no se pudieron leer: " + ex.getMessage());
            return "";
        }
        return sb.toString();
    }

    /**
     * La ficha completa del veredicto en renglones: qué contestó el auditor, dónde hubo problema, la traza de la
     * corrida, el detalle por pregunta, los hallazgos y la huella. Los encabezados en MAYÚSCULAS (el reporte los pone
     * en negrita; la pantalla los resalta).
     */
    public List<String> fichaLineas() {
        List<String> out = new ArrayList<>();
        out.addAll(lineasReporte());
        out.add("");
        out.add("DÓNDE HUBO PROBLEMA (LO QUE MARCÓ EL AUDITOR)");
        List<String> marcadas = preguntasMarcadas();
        if (marcadas.isEmpty()) {
            out.add(preguntas > 0 ? "No marcó ninguna pregunta." : "No se hicieron preguntas.");
        } else {
            for (String m : marcadas) {
                out.add("  - " + m);
            }
        }
        out.add("");
        out.add("TRAZA DE LA CORRIDA");
        out.add("La pidió: " + (usuario == null || usuario.isBlank() ? "sin registrar" : usuario)
                + " · " + milisegundos + " ms"
                + " · tokens " + tokensEntrada + " entrada / " + tokensSalida + " salida"
                + " · costo " + RedaccionVerificacion.costoLegible(costoUsd)
                + (creditosUsd >= 0 ? String.format(" · saldo reportado %.4f USD", creditosUsd) : ""));
        out.add("");
        out.add("RESPUESTAS DEL AUDITOR (UNA POR PREGUNTA)");
        String det = detalleLegible();
        if (det.isEmpty()) {
            out.add(preguntas > 0
                    ? "Sin respuestas legibles guardadas (" + preguntas + " preguntas hechas)."
                    : "No se hicieron preguntas.");
        } else {
            out.add("Las marcadas con <<< MARCADA señalan un problema en la interpretación.");
            for (String l : det.split("\n")) {
                out.add("  " + l);
            }
        }
        String hal = hallazgosLegible();
        if (!hal.isEmpty()) {
            out.add("");
            out.add("HALLAZGOS DEL TEXTO QUE RECIBIÓ EL REDACTOR");
            for (String l : hal.split("\n")) {
                out.add("  " + l);
            }
        }
        if (sinRespuesta != null && !sinRespuesta.isBlank()) {
            out.add("");
            out.add("SIN RESPUESTA LEGIBLE");
            out.add("  " + sinRespuesta);
        }
        if (huella != null && !huella.isBlank()) {
            out.add("");
            out.add("HUELLA DEL TEXTO VERIFICADO (SHA-256)");
            out.add("  " + huella);
            out.add("  Si el texto de la interpretación cambia, este veredicto deja de aplicar.");
        }
        return out;
    }

    /** El detalle por pregunta, una línea por pregunta; {@code ""} si no hubo o el JSON no se lee. */
    public String detalleLegible() {
        if (detalle == null || detalle.isBlank() || "{}".equals(detalle)) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        try {
            for (Map.Entry<String, Map<String, Object>> e : leerDetalle().entrySet()) {
                Map<String, Object> v = e.getValue();
                if (sb.length() > 0) {
                    sb.append(System.lineSeparator());
                }
                sb.append("- ").append(PreguntasVerificacion.etiquetaCorta(e.getKey())).append(": ");
                sb.append(valorLegible(v));
                if (Boolean.TRUE.equals(v.get("marcada"))) {
                    sb.append("   <<< MARCADA");
                }
            }
        } catch (Exception ex) {
            System.err.println("[IA-verificacion] El detalle guardado no se pudo leer: " + ex.getMessage());
            return "";
        }
        return sb.toString();
    }

    /**
     * <b>Dónde hubo problema</b>: las preguntas que el auditor marcó, con el valor que contestó. Lista vacía = no
     * marcó nada (que no se haya verificado lo dice {@link #anotacion}).
     */
    public List<String> preguntasMarcadas() {
        List<String> out = new ArrayList<>();
        if (detalle == null || detalle.isBlank() || "{}".equals(detalle)) {
            return out;
        }
        try {
            for (Map.Entry<String, Map<String, Object>> e : leerDetalle().entrySet()) {
                Map<String, Object> v = e.getValue();
                if (Boolean.TRUE.equals(v.get("marcada"))) {
                    out.add(PreguntasVerificacion.etiquetaCorta(e.getKey()) + " — " + valorLegible(v));
                }
            }
        } catch (Exception ex) {
            System.err.println("[IA-verificacion] El detalle guardado no se pudo leer: " + ex.getMessage());
        }
        return out;
    }

    /** Una línea, para la columna de la bitácora y para los encabezados. */
    public String preguntasMarcadasEnLinea() {
        return String.join(" · ", preguntasMarcadas());
    }

    private Map<String, Map<String, Object>> leerDetalle() throws Exception {
        return MAPPER.readValue(detalle, new TypeReference<Map<String, Map<String, Object>>>() { });
    }

    /** El valor de una respuesta guardada, en palabras (probabilidad, opción o nivel con su sentido). */
    private static String valorLegible(Map<String, Object> v) {
        Object tipo = v.get("tipo");
        if ("verdad".equals(tipo)) {
            return "probabilidad " + v.get("probabilidad");
        }
        if ("opcion".equals(tipo)) {
            return "opción '" + v.get("opcion") + "'";
        }
        if ("escala".equals(tipo)) {
            String nivel = String.valueOf(v.get("nivel"));
            try {
                int i = (int) Double.parseDouble(nivel);
                if (i >= 0 && i < PreguntasVerificacion.NIVELES_SUSTENTO.size()) {
                    return "nivel " + i + " (" + PreguntasVerificacion.NIVELES_SUSTENTO.get(i) + ")";
                }
            } catch (NumberFormatException ignore) {
                // se devuelve el nivel tal como se guardó
            }
            return "nivel " + nivel;
        }
        return String.valueOf(tipo);
    }

    /** true si la verificación corresponde a ese texto (misma huella), o si no hay huella que comparar. */
    public boolean correspondeA(String texto) {
        if (huella == null || huella.isEmpty() || texto == null) {
            return true;
        }
        return huella.equals(TextoIA.huella(texto));
    }

    /** Renglones de la verificación para un reporte (y el detalle de la pantalla): redacción única. */
    public List<String> lineasReporte() {
        return RedaccionVerificacion.lineasReporte(anotacion, backend, modelo, motivo, fecha,
                preguntas, respuestas, marcas, contarHallazgos(false), contarHallazgos(true));
    }

    /** Cuántos hallazgos del lint quedaron guardados ({@code true} = solo graves). */
    private int contarHallazgos(boolean soloGraves) {
        if (hallazgosPayload == null || hallazgosPayload.isBlank()) {
            return 0;
        }
        try {
            JsonNode n = MAPPER.readTree(hallazgosPayload);
            if (!n.isArray()) {
                return 0;
            }
            int c = 0;
            for (JsonNode h : n) {
                if (!soloGraves || h.path("gravedad").asText("").toUpperCase().contains("GRAVE")) {
                    c++;
                }
            }
            return c;
        } catch (Exception ex) {
            return 0;
        }
    }
}
