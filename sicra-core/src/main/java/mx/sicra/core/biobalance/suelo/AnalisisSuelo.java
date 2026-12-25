package mx.sicra.core.biobalance.suelo;

import java.time.LocalDate;
import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;

/**
 * Un análisis de suelo. {@code id} 0 = aún sin guardar; {@code idCiclo} lo pone el servicio (el del lote). Los valores
 * que falten valen 0 (así los guarda la aplicación desde siempre: el diagnóstico reconoce el análisis vacío por ceros).
 */
public record AnalisisSuelo(int id, int idLote, int idCiclo, LocalDate fecha, String claseTextural,
        String observaciones, Map<CampoSuelo, Double> valores) {

    public AnalisisSuelo {
        EnumMap<CampoSuelo, Double> m = new EnumMap<>(CampoSuelo.class);
        if (valores != null) {
            valores.forEach((k, v) -> m.put(k, v == null ? 0d : v));
        }
        valores = Collections.unmodifiableMap(m);
        claseTextural = claseTextural == null ? "" : claseTextural;
        observaciones = observaciones == null ? "" : observaciones;
    }

    /** Análisis nuevo, vacío, del lote y la fecha dados. */
    public static AnalisisSuelo nuevo(int idLote, LocalDate fecha) {
        return new AnalisisSuelo(0, idLote, 0, fecha, "", "", Map.of());
    }

    /** El valor del campo (0 si no se capturó). */
    public double valor(CampoSuelo c) {
        return CalculoSuelo.val(valores, c);
    }

    /** Copia con los derivados (CIC, %, relaciones) recalculados de los meq. */
    public AnalisisSuelo conDerivados() {
        EnumMap<CampoSuelo, Double> m = new EnumMap<>(CampoSuelo.class);
        m.putAll(valores);
        m.putAll(CalculoSuelo.derivados(valores));
        return new AnalisisSuelo(id, idLote, idCiclo, fecha, claseTextural, observaciones, m);
    }

    AnalisisSuelo conIds(int nuevoId, int ciclo) {
        return new AnalisisSuelo(nuevoId, idLote, ciclo, fecha, claseTextural, observaciones, valores);
    }
}
