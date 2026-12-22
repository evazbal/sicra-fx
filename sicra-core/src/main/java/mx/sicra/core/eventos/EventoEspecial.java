package mx.sicra.core.eventos;

/**
 * Marca de evento especial de una actividad ({@code actividadmelgas.Status}): inducción floral, siembra o malla
 * sombra. Son excluyentes. Los Status heredados (4, 5, 8, 12) se leen como {@link #NINGUNO} pero se conservan al
 * guardar mientras el usuario no cambie la marca.
 */
public enum EventoEspecial {
    NINGUNO(1, "Ninguno"),
    INDUCCION(2, "Inducción floral"),
    SIEMBRA(10, "Siembra"),
    MALLA_SOMBRA(20, "Malla sombra");

    private final int status;
    private final String texto;

    EventoEspecial(int status, String texto) {
        this.status = status;
        this.texto = texto;
    }

    public int status() {
        return status;
    }

    public String texto() {
        return texto;
    }

    public static EventoEspecial de(int status) {
        for (EventoEspecial e : values()) {
            if (e.status == status) {
                return e;
            }
        }
        return NINGUNO;
    }
}
