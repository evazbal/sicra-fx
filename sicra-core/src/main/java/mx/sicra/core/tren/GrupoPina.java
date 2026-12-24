package mx.sicra.core.tren;

import java.time.temporal.ChronoUnit;
import java.util.List;

/**
 * Piña: DDS hasta inducir; desde la inducción el reloj se reinicia (DDI). Alertas antes de inducir (en cualquier etapa
 * DDS): viabilidad de la cosecha objetivo (INVIABLE / AGRESIVO / OBJETIVO) y ventana biológica de inducción
 * (BIOLOGICO; con OBJETIVO = AMBOS). Ya inducida, solo «Próxima a cosecha» marca retraso (OBJETIVO).
 */
public class GrupoPina extends ModeloGrupoCultivo {

    public static final String CLAVE = "PINA";
    public static final int ID_CULTIVO = 1;

    @Override
    public String clave() {
        return CLAVE;
    }

    @Override
    public String nombre() {
        return "Piña";
    }

    @Override
    public boolean usaInduccionFloral() {
        return true;
    }

    @Override
    public String organoMuestreoFoliar() {
        return "Hoja D";
    }

    @Override
    public EtapaCalculada clasificar(ContextoFenologico ctx, List<EtapaCultivo> etapas) {
        if (ctx.induccion() == null) {
            return super.clasificar(ctx, etapas);
        }
        long ddi = ChronoUnit.DAYS.between(ctx.induccion(), ctx.hoy());
        return ubicar(ddi, etapas, UnidadTiempo.DDI, ctx);
    }

    @Override
    protected Integer inicioCalculado(EtapaCultivo etapa, ContextoFenologico ctx) {
        ParametrosTren p = ctx.parametros();
        return switch (etapa.clave()) {
            case "VEGETATIVO_TEMPRANO" -> p.finEstablecimiento();
            case "PICO_VEGETATIVO" -> p.finVegetativoTemprano();
            case "FLORACION" -> p.finEmergencia();
            case "DESARROLLO_FRUTO" -> p.finFloracion();
            case "LLENADO" -> p.finDesarrolloFruto();
            // La ETAPA se ancla a la madurez biológica (ciclo post-inducción − margen), no a la cosecha objetivo:
            // una objetivo inalcanzable no debe adelantar la etapa; la objetivo rige solo la ALERTA.
            case "PROXIMA_COSECHA" -> p.cosechaPostInduccion() - p.margenProximaCosecha();
            default -> null;
        };
    }

    @Override
    protected boolean evaluarRetraso(EtapaCultivo etapa, long dias, ContextoFenologico ctx) {
        return tipoAlerta(etapa, dias, ctx) != null;
    }

    @Override
    protected String tipoAlerta(EtapaCultivo etapa, long dias, ContextoFenologico ctx) {
        if (etapa == null) {
            return null;
        }
        if (ctx.induccion() == null) {
            String viab = viabilidadObjetivo(ctx);
            boolean biologico = dias > ctx.parametros().induccionFallback();
            if ("INVIABLE".equals(viab)) {
                return "INVIABLE";                 // raíz: el objetivo nunca fue posible
            }
            if ("OBJETIVO".equals(viab)) {
                return biologico ? "AMBOS" : "OBJETIVO";
            }
            if (biologico) {
                return "BIOLOGICO";
            }
            return "AGRESIVO".equals(viab) ? "AGRESIVO" : null;
        }
        if ("PROXIMA_COSECHA".equals(etapa.clave())) {
            boolean tarde = ctx.cosechaObjetivo() != null ? ctx.hoy().isAfter(ctx.cosechaObjetivo())
                    : dias > ctx.parametros().cosechaPostInduccion();
            return tarde ? "OBJETIVO" : null;
        }
        return null;
    }

    /** INVIABLE (inducir antes del piso biológico), AGRESIVO (antes del rango normal), OBJETIVO (ya pasó) o null. */
    private static String viabilidadObjetivo(ContextoFenologico ctx) {
        Long diasSaInd = ctx.diasSiembraAInduccionObjetivo();
        if (diasSaInd == null) {
            return null;
        }
        if (diasSaInd < ctx.parametros().finVegetativoTemprano()) {
            return "INVIABLE";
        }
        if (diasSaInd < ctx.parametros().induccionOptimaIni()) {
            return "AGRESIVO";
        }
        return ctx.hoy().isAfter(ctx.induccionObjetivo()) ? "OBJETIVO" : null;
    }
}
