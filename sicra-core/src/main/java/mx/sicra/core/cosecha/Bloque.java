package mx.sicra.core.cosecha;

/**
 * Un bloque del detalle de cosecha (tabla {@code cosechadetalle}): fruta de una melga y un tamaño dentro del embarque.
 * Predio, lote y melga van con su nombre solo para mostrarse; lo que cuenta es {@code idMelga}.
 */
public record Bloque(int id, int idMelga, String melga, int idLote, String lote, int idPredio, String predio,
        int idCultivo, String tamano, double estibas, double altoEstiba, int piezasPorTendido, boolean ultimoCorte) {

    public Bloque {
        melga = Textos.limpio(melga);
        lote = Textos.limpio(lote);
        predio = Textos.limpio(predio);
        tamano = Textos.limpio(tamano);
    }

    public double piezas() {
        return CalculoCosecha.piezas(estibas, altoEstiba, piezasPorTendido);
    }

    /** Mismos datos capturados (sin comparar el id ni los nombres para mostrar). */
    public boolean mismoContenido(Bloque o) {
        return o != null && idMelga == o.idMelga && tamano.equals(o.tamano) && Textos.igual(estibas, o.estibas)
                && Textos.igual(altoEstiba, o.altoEstiba) && piezasPorTendido == o.piezasPorTendido
                && ultimoCorte == o.ultimoCorte;
    }
}
