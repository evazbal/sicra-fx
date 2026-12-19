package mx.sicra.core.variedades;

import java.util.ArrayList;
import java.util.List;

/**
 * Quién usa una variedad.
 *
 * @param melgas    melgas con {@code idVariedad}
 * @param etapas    etapas fenológicas propias de la variedad ({@code cat_etapa_cultivo.idVariedad})
 * @param programas programas nutricionales cuyo texto {@code prognut.Variedad} es exactamente su nombre
 */
public record UsosVariedad(int melgas, int etapas, int programas) {

    public boolean enUso() {
        return melgas + etapas + programas > 0;
    }

    /** Si la usan melgas o etapas, su cultivo ya no puede cambiar (quedarían en un cultivo que no es el suyo). */
    public boolean fijaCultivo() {
        return melgas + etapas > 0;
    }

    /** Ej. "347 melgas y 40 programas nutricionales". Vacío si no está en uso. */
    public String descripcion() {
        return unir(melgas, etapas, programas);
    }

    /** Lo que fija el cultivo: "347 melgas y 2 etapas fenológicas". */
    public String descripcionCultivo() {
        return unir(melgas, etapas, 0);
    }

    private static String unir(int melgas, int etapas, int programas) {
        List<String> partes = new ArrayList<>();
        agregar(partes, melgas, "melga", "melgas");
        agregar(partes, etapas, "etapa fenológica", "etapas fenológicas");
        agregar(partes, programas, "programa nutricional", "programas nutricionales");
        if (partes.size() <= 1) {
            return String.join("", partes);
        }
        return String.join(", ", partes.subList(0, partes.size() - 1)) + " y " + partes.get(partes.size() - 1);
    }

    private static void agregar(List<String> partes, int n, String singular, String plural) {
        if (n > 0) {
            partes.add(n + " " + (n == 1 ? singular : plural));
        }
    }
}
