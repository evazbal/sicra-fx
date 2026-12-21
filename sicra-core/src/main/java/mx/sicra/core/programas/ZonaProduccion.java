package mx.sicra.core.programas;

import mx.sicra.core.nutricion.RangosBalance;

/** Zona de producción (tabla {@code balancenutrientes}): la banda de diseño de las relaciones X/K de un cultivo. */
public record ZonaProduccion(int id, String region, RangosBalance rangos) {

    @Override
    public String toString() {
        return region;
    }
}
