package mx.sicra.core.maquinaria;

/** Tipo de una orden de servicio (columna Tipo de maquinaria_mantenimiento). */
public enum TipoMtto {
    PREVENTIVO("Preventivo"), CORRECTIVO("Correctivo");

    private final String etiqueta;

    TipoMtto(String etiqueta) {
        this.etiqueta = etiqueta;
    }

    public String etiqueta() {
        return etiqueta;
    }

    @Override
    public String toString() {
        return etiqueta;
    }
}
