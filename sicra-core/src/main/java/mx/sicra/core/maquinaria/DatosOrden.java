package mx.sicra.core.maquinaria;

import java.time.LocalDate;
import java.util.List;

/**
 * Cabecera de una orden de servicio y los servicios del catálogo que incluye.
 *
 * @param lectura horómetro u odómetro al hacer el servicio ({@code null} en equipos sin medidor)
 */
public record DatosOrden(LocalDate fecha, Double lectura, TipoMtto tipo, String observaciones, List<Integer> servicios) {

    public DatosOrden {
        servicios = List.copyOf(servicios);
    }
}
