package mx.sicra.core.lotes;

/**
 * Un predio (terreno) de la empresa.
 *
 * @param tenencia ASOCIACION, PROPIO, RENTADO u OTRO ({@link #TENENCIAS})
 */
public record Predio(int id, int idEmpresa, String nombre, int idMunicipio, String municipio, double superficie,
        String propietario, String tenencia) {

    /** Tipos de tenencia, en el orden del combo. */
    public static final java.util.List<String> TENENCIAS = java.util.List.of("ASOCIACION", "PROPIO", "RENTADO", "OTRO");

    public boolean rentado() {
        return "RENTADO".equals(tenencia);
    }

    @Override
    public String toString() {
        return nombre;
    }
}
