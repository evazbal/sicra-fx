package mx.sicra.core.maquinaria;

/** Medidor del equipo (columna {@code maquinaria.UnidadUso}): horómetro, odómetro o ninguno (implementos). */
public enum UnidadUso {
    HORAS("Horas (horómetro)", "h"), KM("Kilómetros (odómetro)", "km"), NINGUNO("Sin medidor", "");

    private final String etiqueta, abreviatura;

    UnidadUso(String etiqueta, String abreviatura) {
        this.etiqueta = etiqueta;
        this.abreviatura = abreviatura;
    }

    public String etiqueta() {
        return etiqueta;
    }

    /** «h», «km» o vacío. */
    public String abreviatura() {
        return abreviatura;
    }

    public boolean llevaLecturas() {
        return this != NINGUNO;
    }

    @Override
    public String toString() {
        return etiqueta;
    }
}
