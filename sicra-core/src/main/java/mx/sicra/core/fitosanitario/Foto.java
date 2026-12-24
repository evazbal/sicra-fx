package mx.sicra.core.fitosanitario;

/** Foto de la galería del agente, SIN los bytes (se leen aparte, bajo demanda). Fila de {@code fito_foto}. */
public record Foto(int id, int idAgente, Integer idFicha, String etiqueta, Integer orden, Catalogo catalogo) {

    public Foto {
        etiqueta = Textos.limpio(etiqueta);
        catalogo = catalogo == null ? Catalogo.NUEVO : catalogo;
    }
}
