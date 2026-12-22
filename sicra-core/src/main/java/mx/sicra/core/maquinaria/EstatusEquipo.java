package mx.sicra.core.maquinaria;

/** Situación del equipo (columna {@code maquinaria.Estatus}). BAJA se pone con «Dar de baja», no en la captura. */
public enum EstatusEquipo {
    ACTIVO("Activo"), EN_TALLER("En taller"), BAJA("De baja");

    private final String etiqueta;

    EstatusEquipo(String etiqueta) {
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
