package mx.sicra.core.biobalance.foliar;

import java.time.LocalDate;
import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;

/**
 * Un análisis foliar. {@code id} 0 = aún sin guardar; {@code idCiclo} lo pone el servicio (el del lote). Los valores
 * que falten valen 0, como los guarda la aplicación desde siempre.
 */
public record AnalisisFoliar(int id, int idLote, int idCiclo, LocalDate fecha, String etapa, int idFuente,
        String identificacion, String observaciones, Map<CampoFoliar, Double> valores) {

    public AnalisisFoliar {
        EnumMap<CampoFoliar, Double> m = new EnumMap<>(CampoFoliar.class);
        if (valores != null) {
            valores.forEach((k, v) -> m.put(k, v == null ? 0d : v));
        }
        valores = Collections.unmodifiableMap(m);
        etapa = etapa == null ? "" : etapa;
        identificacion = identificacion == null ? "" : identificacion;
        observaciones = observaciones == null ? "" : observaciones;
    }

    public double valor(CampoFoliar c) {
        Double d = valores.get(c);
        return d == null ? 0 : d;
    }

    AnalisisFoliar conIds(int nuevoId, int ciclo) {
        return new AnalisisFoliar(nuevoId, idLote, ciclo, fecha, etapa, idFuente, identificacion, observaciones,
                valores);
    }
}
