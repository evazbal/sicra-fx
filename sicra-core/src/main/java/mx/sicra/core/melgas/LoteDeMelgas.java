package mx.sicra.core.melgas;

/** Un lote en el combo del selector de melga. */
public record LoteDeMelgas(int id, String predio, String lote, String ciclo) {

    @Override
    public String toString() {
        return predio + " · " + lote + (ciclo == null || ciclo.isBlank() ? "" : " · " + ciclo);
    }
}
