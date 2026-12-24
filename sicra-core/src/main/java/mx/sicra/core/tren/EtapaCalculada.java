package mx.sicra.core.tren;

/**
 * Dónde quedó una melga: su etapa, los días que lleva (en la unidad de la etapa) y la alerta, si la hay.
 *
 * @param tipoAlerta INVIABLE, AGRESIVO, OBJETIVO, BIOLOGICO, AMBOS, RETRASO (otros cultivos) o null
 */
public record EtapaCalculada(EtapaCultivo etapa, int dias, String tipoAlerta) {

    /** Se pinta en rojo o ámbar. */
    public boolean excede() {
        return tipoAlerta != null;
    }

    public String clave() {
        return etapa == null ? null : etapa.clave();
    }

    public UnidadTiempo unidad() {
        return etapa == null ? UnidadTiempo.DDS : etapa.unidad();
    }
}
