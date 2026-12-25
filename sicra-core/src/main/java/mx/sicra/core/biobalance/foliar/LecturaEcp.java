package mx.sicra.core.biobalance.foliar;

import java.time.LocalDate;

/**
 * Una lectura de extracto de peciolo (savia; tabla {@code bio_ecp}), en ppm. Los analitos sin dato van en null.
 * {@code dds}: días después de la siembra (la más temprana del lote), o null si el lote no tiene siembra.
 */
public record LecturaEcp(int id, int idLote, int idCiclo, LocalDate fecha, Integer dds, Double no3n, Double k,
        Double ca, Double p, Double na, String metodo, String observaciones) {

    public LecturaEcp {
        metodo = metodo == null ? "" : metodo;
        observaciones = observaciones == null ? "" : observaciones;
    }

    /** «45 DDS» o «s/siembra». */
    public String ddsTexto() {
        return dds == null ? "s/siembra" : dds + " DDS";
    }
}
