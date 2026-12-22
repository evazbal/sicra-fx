package mx.sicra.core.maquinaria;

/** Tipo de equipo (columna {@code maquinaria.Tipo}); el orden es el de los combos. */
public enum TipoEquipo {
    TRACTOR("Tractor"), ASPERSORA("Aspersora"), PICKUP("Pick-up"), CAMION("Camión"), IMPLEMENTO("Implemento"),
    OTRO("Otro");

    private final String etiqueta;

    TipoEquipo(String etiqueta) {
        this.etiqueta = etiqueta;
    }

    public String etiqueta() {
        return etiqueta;
    }

    /** Unidad que se sugiere al elegir el tipo: los implementos no llevan medidor; camiones y pick-ups, km. */
    public UnidadUso unidadSugerida() {
        return switch (this) {
            case IMPLEMENTO -> UnidadUso.NINGUNO;
            case CAMION, PICKUP -> UnidadUso.KM;
            default -> UnidadUso.HORAS;
        };
    }

    @Override
    public String toString() {
        return etiqueta;
    }
}
