package mx.sicra.core.tren;

import java.time.LocalDate;

/**
 * Una melga activa ubicada en el Tren de seguimiento.
 *
 * @param etapa                 clave de la etapa ({@code COSECHADA} si ya se cosechó); null si no cae en ninguna
 * @param dias                  días en la unidad de la etapa (DDS o DDI)
 * @param tipoAlerta            INVIABLE, AGRESIVO, OBJETIVO, BIOLOGICO, AMBOS, RETRASO o null
 * @param cosechaObjetivo       cosecha objetivo EFECTIVA: propia de la melga &gt; siembra + ciclo del lote &gt; la del lote
 * @param origenCosechaObjetivo «propia», «derivada (siembra + N d)», «heredada del lote» o null
 * @param cicloObjetivoDias     días de la siembra a la cosecha objetivo (si es positivo)
 * @param desfaseInduccionDias  inducción real − inducción objetivo (+ tarde, − antes); null si falta alguna
 */
public record MelgaTren(int idMelga, int idEmpresa, int idPredio, int idLote, int idCiclo, int idCultivo, Integer idVariedad,
        String fertilidadSuelo, String predio, String lote, String melga, double superficie, int plantas,
        LocalDate siembra, LocalDate induccion, boolean cosechada, int idGrupoCultivo, String claveGrupo,
        boolean usaInduccionFloral, LocalDate cosechaObjetivo, String origenCosechaObjetivo, Integer cicloObjetivoDias,
        String etapa, UnidadTiempo unidad, int dias, String tipoAlerta, Integer desfaseInduccionDias) {

    public static final String COSECHADA = "COSECHADA";

    /** Requiere atención (se pinta en rojo o ámbar). */
    public boolean excede() {
        return tipoAlerta != null;
    }

    /** «120 DDS» / «35 DDI». */
    public String diasConUnidad() {
        return dias + " " + (unidad == null ? UnidadTiempo.DDS : unidad);
    }
}
