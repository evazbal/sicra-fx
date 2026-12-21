package mx.sicra.core.nutricion;

/**
 * Banda de diseño de la zona de producción (tabla {@code balancenutrientes}): mínimo y máximo de cada relación
 * nutriente/K.
 */
public record RangosBalance(float nMin, float nMax, float pMin, float pMax, float caMin, float caMax, float mgMin,
        float mgMax, float sMin, float sMax) {
}
