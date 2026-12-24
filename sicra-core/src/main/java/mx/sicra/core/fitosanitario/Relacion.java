package mx.sicra.core.fitosanitario;

/**
 * Relación del agente con otro (vector de, transmitida por, facilitador, antagonista, hospedero alterno). Fila de
 * {@code fito_relacion}; el otro agente va por su id (el nombre es solo para mostrar).
 */
public record Relacion(int idAgenteRel, String agenteRel, String tipo, String notas) {

    public Relacion {
        agenteRel = Textos.limpio(agenteRel);
        tipo = Textos.limpio(tipo).isEmpty() ? ReglasFito.TIPO_RELACION_POR_OMISION : tipo.strip();
        notas = Textos.limpio(notas);
    }

    /** Igual en lo que se guarda. */
    public boolean mismo(Relacion o) {
        return o != null && idAgenteRel == o.idAgenteRel && tipo.equals(o.tipo) && notas.equals(o.notas);
    }
}
