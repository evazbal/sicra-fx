package mx.sicra.core.lotes;

/** Cultivo que se puede asignar a un lote, con las banderas de su grupo que gobiernan la captura. */
public record CultivoLote(int id, String nombre, boolean requiereTipoPlanta, boolean seSubdivideEnMelgas,
        boolean usaInduccionFloral) {

    @Override
    public String toString() {
        return nombre;
    }
}
