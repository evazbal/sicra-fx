package mx.sicra.core.cobranza;

/** Un lote de la empresa para el filtro de reportes: «NOMBRE / CICLO». */
public record LoteCobranza(int id, String nombre) {

    @Override
    public String toString() {
        return nombre;
    }
}
