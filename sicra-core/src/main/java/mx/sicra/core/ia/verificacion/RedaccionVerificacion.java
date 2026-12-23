package mx.sicra.core.ia.verificacion;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/**
 * Redacción única de la verificación: la pantalla de la interpretación, la bitácora y los reportes (Tren,
 * BioBalance, bitácora) dicen lo mismo con las mismas palabras.
 */
public final class RedaccionVerificacion {

    private RedaccionVerificacion() {
    }

    /**
     * Nombre legible del servicio que auditó: la capa de decisiones ({@code TYPESAFE}) es <b>Jev</b>. Para otro
     * backend se devuelve el propio nombre, sin inventarle una marca.
     */
    public static String nombreAuditor(String backend) {
        if (backend == null || backend.isBlank()) {
            return "";
        }
        if ("TYPESAFE".equalsIgnoreCase(backend)) {
            return "Jev (TypeSafe)";
        }
        return backend;
    }

    /** "sin observaciones" / "1 observación" / "N observaciones". */
    public static String observaciones(int marcas) {
        if (marcas <= 0) {
            return "sin observaciones";
        }
        return marcas + (marcas == 1 ? " observación" : " observaciones");
    }

    /** Cómo quedó la verificación, en español y sin siglas de la base. */
    public static String estadoLegible(String anotacion) {
        if (sinVerificar(anotacion)) {
            return "Sin verificación independiente";
        }
        if ("VERIFICADO_INDEPENDIENTE".equals(anotacion)) {
            return "Verificado (auditor independiente)";
        }
        if ("VERIFICADO_MISMO_MODELO".equals(anotacion)) {
            return "Revisión débil (mismo modelo)";
        }
        return anotacion;
    }

    public static boolean sinVerificar(String anotacion) {
        return anotacion == null || anotacion.isBlank() || "SIN_VERIFICAR".equals(anotacion);
    }

    /** Costo en dólares con la precisión que reporta el servicio, o {@code "—"} si no lo reportó. */
    public static String costoLegible(double costoUsd) {
        return costoUsd >= 0 ? String.format("%.6f USD", costoUsd) : "—";
    }

    /**
     * Los renglones con los datos del auditor —quién revisó, con qué modelo, cuándo y qué contestó— que se
     * imprimen en los reportes y se leen en el detalle. Si no hubo verificación lo dice con el motivo. No incluye
     * el costo (dato interno del gasto de IA).
     */
    public static List<String> lineasReporte(String anotacion, String backend, String modelo, String motivo,
            Date fecha, int preguntas, int respuestas, int marcas, int hallazgosPayload, int gravesPayload) {
        List<String> out = new ArrayList<>();
        String modeloLegible = (modelo == null || modelo.isBlank()) ? "modelo sin registrar" : modelo;
        String fechaTxt = fecha == null ? "" : new SimpleDateFormat("dd/MM/yyyy HH:mm").format(fecha);
        boolean sinVerificar = sinVerificar(anotacion);

        if (sinVerificar) {
            out.add("Verificación de la interpretación: sin verificación independiente"
                    + (motivo == null || motivo.isBlank() ? "." : " — " + motivo));
        } else if ("VERIFICADO_INDEPENDIENTE".equals(anotacion)) {
            String servicio = nombreAuditor(backend);
            out.add("Verificación de la interpretación: auditor independiente"
                    + (servicio.isEmpty() ? "" : " " + servicio) + " · modelo " + modeloLegible
                    + (fechaTxt.isEmpty() ? "" : " · " + fechaTxt));
        } else {
            out.add("Verificación de la interpretación: la hizo el mismo modelo que la redactó ("
                    + modeloLegible + ")" + (fechaTxt.isEmpty() ? "" : " · " + fechaTxt)
                    + " — revisión débil: comparte los puntos ciegos del redactor");
        }
        if (!sinVerificar && preguntas > 0) {
            out.add("Contestó " + respuestas + " de " + preguntas + " preguntas · " + observaciones(marcas));
        }
        if (hallazgosPayload > 0) {
            out.add("Se revisó también el texto que recibió el asesor: " + hallazgosPayload + " hallazgo(s)"
                    + (gravesPayload > 0 ? ", " + gravesPayload + " grave(s)" : "")
                    + " (el detalle está en el sistema).");
        }
        return out;
    }
}
