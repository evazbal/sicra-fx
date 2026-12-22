package mx.sicra.core.maquinaria;

/** A qué equipos aplica un servicio del catálogo: solo FILTRA los combos, nunca bloquea. */
public enum AplicaA {
    TODOS("Todos los equipos"), MOTORIZADO("Equipos con motor"), IMPLEMENTO("Implementos");

    private final String etiqueta;

    AplicaA(String etiqueta) {
        this.etiqueta = etiqueta;
    }

    public String etiqueta() {
        return etiqueta;
    }

    /** ¿Se ofrece para este tipo de equipo? */
    public boolean aplicaA(TipoEquipo tipo) {
        return switch (this) {
            case TODOS -> true;
            case IMPLEMENTO -> tipo == TipoEquipo.IMPLEMENTO;
            case MOTORIZADO -> tipo != TipoEquipo.IMPLEMENTO;
        };
    }

    @Override
    public String toString() {
        return etiqueta;
    }
}
