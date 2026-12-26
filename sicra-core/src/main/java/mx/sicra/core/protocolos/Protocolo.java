package mx.sicra.core.protocolos;

/**
 * Plantilla de protocolo de cultivo ({@code cat_protocolos_nutricion}). {@code id} 0 = aún sin guardar.
 * {@code rendimiento} null = sin objetivo. {@code eventos} e {@code induccion} solo informan en la lista.
 */
public record Protocolo(int id, String nombre, String descripcion, int idCultivo, String cultivo, int mesInicio,
        int mesFin, int densidad, Double rendimiento, boolean activo, int eventos, boolean induccion) {

    public Protocolo {
        nombre = nombre == null ? "" : nombre;
        descripcion = descripcion == null ? "" : descripcion;
        cultivo = cultivo == null ? "" : cultivo;
    }

    /** Nuevo, con los valores de siempre (siembra todo el año, 50,000 plantas/ha). */
    public static Protocolo nuevo(int idCultivo) {
        return new Protocolo(0, "", "", idCultivo, "", 1, 12, 50000, null, true, 0, false);
    }

    private static final String[] MESES = {"Ene", "Feb", "Mar", "Abr", "May", "Jun", "Jul", "Ago", "Sep", "Oct",
        "Nov", "Dic"};

    /** «Ene–Dic»; con un mes fuera de 1-12 lo muestra tal cual («Ene–14»). */
    public String periodo() {
        return mes(mesInicio) + "–" + mes(mesFin);
    }

    static String mes(int m) {
        return m >= 1 && m <= 12 ? MESES[m - 1] : String.valueOf(m);
    }
}
