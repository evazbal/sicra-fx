package mx.sicra.core.tren;

import java.time.temporal.ChronoUnit;
import java.util.List;

/**
 * Modelo de manejo de un grupo de cultivo. Aquí vive el ALGORITMO (cómo se mide el tiempo fenológico, qué es retraso);
 * los PARÁMETROS (etapas, nombres, colores, umbrales) viven en {@code cat_etapa_cultivo} y {@code
 * configuracion_sistema}. Por omisión: DDS puro contra las etapas del catálogo (granos, tubérculos, hortalizas); piña
 * reinicia el reloj al inducir.
 */
public abstract class ModeloGrupoCultivo {

    /** Clave estable del grupo en {@code cat_grupo_cultivo}. */
    public abstract String clave();

    public abstract String nombre();

    /** El ciclo se parte en pre y post inducción floral (DDS y DDI). */
    public boolean usaInduccionFloral() {
        return false;
    }

    /** La unidad productiva no termina al cosechar: vuelve a producir. */
    public boolean esPerenne() {
        return false;
    }

    /** Órgano de referencia para el muestreo foliar de este grupo. */
    public String organoMuestreoFoliar() {
        return "Hoja recién madura";
    }

    /** Ubica la melga dentro de las etapas de su grupo (por omisión: DDS contra las etapas DDS). */
    public EtapaCalculada clasificar(ContextoFenologico ctx, List<EtapaCultivo> etapas) {
        long dds = ChronoUnit.DAYS.between(ctx.siembra(), ctx.hoy());
        return ubicar(dds, etapas, UnidadTiempo.DDS, ctx);
    }

    /** Día de inicio de la etapa: el fijo del catálogo o el que calcula el modelo; null si no sabe resolverlo. */
    public Integer inicioDeEtapa(EtapaCultivo etapa, ContextoFenologico ctx) {
        return etapa.diaInicio() != null ? etapa.diaInicio() : inicioCalculado(etapa, ctx);
    }

    /** La última etapa visible de esa unidad cuyo inicio ya se alcanzó, con su alerta. */
    protected final EtapaCalculada ubicar(long dias, List<EtapaCultivo> etapas, UnidadTiempo unidad,
            ContextoFenologico ctx) {
        EtapaCultivo elegida = null;
        for (EtapaCultivo e : etapas) {
            if (e.unidad() != unidad || !e.visibleEnTren()) {
                continue;
            }
            Integer inicio = inicioDeEtapa(e, ctx);
            if (inicio == null) {
                continue;               // frontera que este grupo no sabe resolver
            }
            if (dias >= inicio && (elegida == null || e.orden() > elegida.orden())) {
                elegida = e;
            }
        }
        return new EtapaCalculada(elegida, (int) dias, tipoAlerta(elegida, dias, ctx));
    }

    /** Inicio de una etapa con frontera calculada; null si el grupo no la reconoce. */
    protected Integer inicioCalculado(EtapaCultivo etapa, ContextoFenologico ctx) {
        return null;
    }

    /** Qué cuenta como retraso (por omisión nada). */
    protected boolean evaluarRetraso(EtapaCultivo etapa, long dias, ContextoFenologico ctx) {
        return false;
    }

    /** Tipo de alerta; por omisión «RETRASO» si {@link #evaluarRetraso}. */
    protected String tipoAlerta(EtapaCultivo etapa, long dias, ContextoFenologico ctx) {
        return evaluarRetraso(etapa, dias, ctx) ? "RETRASO" : null;
    }
}
