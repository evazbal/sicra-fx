package mx.sicra.core.gastos;

import java.time.LocalDate;
import java.util.List;

/** Un servicio cuyo rango tuvo días sin lotes vigentes: su costo se repartió solo en los demás días. */
public record AvisoReparto(String servicio, List<LocalDate> diasOmitidos) {

    public AvisoReparto {
        diasOmitidos = List.copyOf(diasOmitidos);
    }
}
