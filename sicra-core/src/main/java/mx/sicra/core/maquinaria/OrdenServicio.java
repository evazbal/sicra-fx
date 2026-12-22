package mx.sicra.core.maquinaria;

import java.time.LocalDate;
import mx.sicra.core.gastos.Folio;

/**
 * Una orden de servicio: actividad distribuible de origen Maquinaria (su folio y su costo) con sus servicios.
 *
 * @param id    idActividadesDistribuibles
 * @param total mano de obra + insumos + servicios
 */
public record OrdenServicio(int id, int idMaquinaria, int boleta, LocalDate fecha, Double lectura, TipoMtto tipo,
        String observaciones, int servicios, double total) {

    public String folio() {
        return Folio.formato(Folio.MAQUINARIA, boleta);
    }
}
