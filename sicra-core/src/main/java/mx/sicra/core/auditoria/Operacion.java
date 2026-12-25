package mx.sicra.core.auditoria;

/** La operación que deja la bitácora, con su nombre para el usuario (en la base queda el verbo SQL). */
public enum Operacion {

    ALTA("INSERT", "Alta"),
    CAMBIO("UPDATE", "Cambio"),
    BAJA("DELETE", "Baja");

    private final String sql;
    private final String nombre;

    Operacion(String sql, String nombre) {
        this.sql = sql;
        this.nombre = nombre;
    }

    /** Como se guarda en {@code auditoria.operacion}: INSERT, UPDATE o DELETE. */
    public String sql() {
        return sql;
    }

    public String nombre() {
        return nombre;
    }

    /** La operación de un verbo SQL guardado, o null si no es ninguno de los tres. */
    public static Operacion de(String sql) {
        for (Operacion o : values()) {
            if (o.sql.equalsIgnoreCase(sql)) {
                return o;
            }
        }
        return null;
    }

    @Override
    public String toString() {
        return nombre;
    }
}
