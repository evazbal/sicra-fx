package mx.sicra.core.fitosanitario;

/**
 * De dónde viene un agente, ficha o foto: del catálogo SICRA (con su clave y versión) o capturado aquí (LOCAL).
 * {@code modificadoLocal}: era del catálogo pero se editó aquí, y la sincronización lo respeta.
 */
public record Catalogo(String clave, String origen, int version, boolean modificadoLocal) {

    public static final String SICRA = "SICRA";
    public static final String LOCAL = "LOCAL";
    public static final Catalogo NUEVO = new Catalogo(null, LOCAL, 0, false);

    public Catalogo {
        origen = SICRA.equals(origen) ? SICRA : LOCAL;
    }

    public boolean esDeCatalogo() {
        return SICRA.equals(origen);
    }

    /** La sincronización puede actualizarlo: es del catálogo, no se editó aquí y la versión que llega es mayor. */
    public boolean actualizablePor(int versionNueva) {
        return esDeCatalogo() && !modificadoLocal && versionNueva > version;
    }
}
