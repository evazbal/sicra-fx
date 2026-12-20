package mx.sicra.core.cultivos;

import java.math.BigDecimal;

/**
 * Rangos de CE (dS/m) que tolera el cultivo y los textos que recibe la IA al interpretar aplicaciones
 * (cultivo_ce_referencia). Cualquier campo puede ir vacío ({@code null}).
 *
 * @param foliarMin    inicio del rango óptimo de CE foliar
 * @param foliarMax    fin del rango óptimo de CE foliar
 * @param foliarMaxima CE foliar máxima tolerable
 * @param sueloMin     inicio del rango óptimo de CE al suelo
 * @param sueloMax     fin del rango óptimo de CE al suelo
 * @param sueloMaxima  CE al suelo máxima tolerable
 * @param mitigantes   insumos o estrategias para mitigar una CE alta
 * @param notas        qué significa cada banda de CE
 * @param via          cómo se aplica la solución y por dónde la absorbe la planta
 * @param concentracion concentración tolerable por edad/etapa y horario
 */
public record ReferenciaCE(BigDecimal foliarMin, BigDecimal foliarMax, BigDecimal foliarMaxima,
        BigDecimal sueloMin, BigDecimal sueloMax, BigDecimal sueloMaxima,
        String mitigantes, String notas, String via, String concentracion) {

    /** Sin ningún dato. */
    public static final ReferenciaCE VACIA = new ReferenciaCE(null, null, null, null, null, null, null, null, null, null);

    /** ¿No tiene ningún valor ni texto? (entonces no se guarda fila). */
    public boolean vacia() {
        return foliarMin == null && foliarMax == null && foliarMaxima == null && sueloMin == null
                && sueloMax == null && sueloMaxima == null && blanco(mitigantes) && blanco(notas) && blanco(via)
                && blanco(concentracion);
    }

    /** ¿Tiene algún valor de CE? */
    public boolean tieneRangos() {
        return foliarMin != null || foliarMax != null || foliarMaxima != null || sueloMin != null
                || sueloMax != null || sueloMaxima != null;
    }

    private static boolean blanco(String s) {
        return s == null || s.isBlank();
    }
}
