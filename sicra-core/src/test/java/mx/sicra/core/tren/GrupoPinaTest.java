package mx.sicra.core.tren;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Alertas y etapas de piña con fechas fijas (sin base). Umbrales como en producción: establecimiento 45, vegetativo
 * temprano 150 (piso biológico), ventana de inducción 210-270, post-inducción 165, margen 15; floración 45/80/120.
 */
class GrupoPinaTest {

    static final ParametrosTren P = new ParametrosTren(45, 150, 45, 80, 120, 270, 15, 165, 210);
    static final String C = EtapaCultivo.FRONTERA_CONFIGURACION_SISTEMA;
    /** Como cat_etapa_cultivo de piña: inicios calculados salvo los fijos en 0. */
    static final List<EtapaCultivo> ETAPAS = List.of(
            new EtapaCultivo("ESTABLECIMIENTO", "Establecimiento", 1, UnidadTiempo.DDS, 0, null, "#2D8E85", true),
            new EtapaCultivo("VEGETATIVO_TEMPRANO", "Vegetativo Temprano", 2, UnidadTiempo.DDS, null, C, "#58955B", true),
            new EtapaCultivo("PICO_VEGETATIVO", "Pico Vegetativo", 3, UnidadTiempo.DDS, null, C, "#D0882D", true),
            new EtapaCultivo("EMERGENCIA", "Emergencia", 4, UnidadTiempo.DDI, 0, null, "#2D7169", true),
            new EtapaCultivo("FLORACION", "Floración", 5, UnidadTiempo.DDI, null, C, "#476D8B", true),
            new EtapaCultivo("DESARROLLO_FRUTO", "Desarrollo", 6, UnidadTiempo.DDI, null, C, "#4C5BA6", true),
            new EtapaCultivo("LLENADO", "Llenado", 7, UnidadTiempo.DDI, null, C, "#8C3A46", true),
            new EtapaCultivo("PROXIMA_COSECHA", "Próxima a Cosecha", 8, UnidadTiempo.DDI, null, C, "#B6632D", true),
            new EtapaCultivo("COSECHADA", "Cosechada", 9, UnidadTiempo.DDI, null,
                    EtapaCultivo.FRONTERA_BANDERA_COSECHADA, "#6B7573", false));

    static final LocalDate SIEMBRA = LocalDate.of(2026, 1, 1);
    final GrupoPina pina = new GrupoPina();

    EtapaCalculada en(int dds, LocalDate induccion, LocalDate objetivo) {
        return pina.clasificar(new ContextoFenologico(SIEMBRA.plusDays(dds), SIEMBRA, induccion, objetivo, P), ETAPAS);
    }

    /** Cosecha objetivo tal que la inducción objetivo cae a {@code diasInd} DDS. */
    static LocalDate objetivoConInduccionA(int diasInd) {
        return SIEMBRA.plusDays(diasInd + P.cosechaPostInduccion());
    }

    @Test
    void etapasPorDdsYDdi() {
        assertEquals("ESTABLECIMIENTO", en(10, null, null).clave());
        assertEquals("VEGETATIVO_TEMPRANO", en(45, null, null).clave());
        assertEquals("PICO_VEGETATIVO", en(150, null, null).clave());
        assertEquals(UnidadTiempo.DDS, en(150, null, null).unidad());
        LocalDate ind = SIEMBRA.plusDays(240);
        assertEquals("EMERGENCIA", en(250, ind, null).clave());          // 10 DDI
        assertEquals(10, en(250, ind, null).dias());
        assertEquals(UnidadTiempo.DDI, en(250, ind, null).unidad());
        assertEquals("FLORACION", en(240 + 45, ind, null).clave());
        assertEquals("DESARROLLO_FRUTO", en(240 + 80, ind, null).clave());
        assertEquals("LLENADO", en(240 + 120, ind, null).clave());
        assertEquals("PROXIMA_COSECHA", en(240 + 150, ind, null).clave()); // 165 − 15
        assertNull(en(-5, null, null).clave());                            // sembrada a futuro: sin etapa
    }

    @Test
    void sinObjetivoSoloAlertaBiologica() {
        assertNull(en(270, null, null).tipoAlerta());
        assertEquals("BIOLOGICO", en(271, null, null).tipoAlerta());
        assertTrue(en(271, null, null).excede());
    }

    @Test
    void viabilidadDelObjetivoAntesDeInducir() {
        // inducir antes del piso biológico (150 DDS): imposible, desde la primera etapa
        assertEquals("INVIABLE", en(20, null, objetivoConInduccionA(149)).tipoAlerta());
        // entre el piso y el rango normal (150-209): solo acelerando
        assertEquals("AGRESIVO", en(20, null, objetivoConInduccionA(150)).tipoAlerta());
        assertEquals("AGRESIVO", en(20, null, objetivoConInduccionA(209)).tipoAlerta());
        // en rango normal: nada hasta que pasa la inducción objetivo
        assertNull(en(220, null, objetivoConInduccionA(230)).tipoAlerta());
        assertNull(en(230, null, objetivoConInduccionA(230)).tipoAlerta());
        assertEquals("OBJETIVO", en(231, null, objetivoConInduccionA(230)).tipoAlerta());
        // pasó la inducción objetivo y además la ventana biológica
        assertEquals("AMBOS", en(271, null, objetivoConInduccionA(230)).tipoAlerta());
        // INVIABLE gana aunque también sea biológico
        assertEquals("INVIABLE", en(300, null, objetivoConInduccionA(100)).tipoAlerta());
    }

    @Test
    void yaInducidaSoloProximaACosechaAlerta() {
        LocalDate ind = SIEMBRA.plusDays(240);
        LocalDate objetivo = ind.plusDays(170);
        assertNull(en(240 + 100, ind, objetivo).tipoAlerta());             // llenado: nunca alerta
        assertNull(en(240 + 170, ind, objetivo).tipoAlerta());             // el día objetivo aún no es tarde
        assertEquals("OBJETIVO", en(240 + 171, ind, objetivo).tipoAlerta());
        // sin objetivo: tarde al pasar el ciclo post-inducción
        assertNull(en(240 + 165, ind, null).tipoAlerta());
        assertEquals("OBJETIVO", en(240 + 166, ind, null).tipoAlerta());
        // una inducción ya hecha no se juzga por viabilidad
        assertFalse(en(240 + 50, ind, objetivoConInduccionA(100)).excede());
    }

    @Test
    void otrosGruposDdsSinAlertasYPinaPorOmision() {
        List<EtapaCultivo> granos = List.of(
                new EtapaCultivo("SIEMBRA", "Siembra", 1, UnidadTiempo.DDS, 0, null, "#2D8E85", true),
                new EtapaCultivo("EMERGENCIA", "Emergencia", 2, UnidadTiempo.DDS, 8, null, "#58955B", true));
        EtapaCalculada e = ModelosCultivo.GRANOS.clasificar(
                new ContextoFenologico(SIEMBRA.plusDays(400), SIEMBRA, null, SIEMBRA.plusDays(10), P), granos);
        assertEquals("EMERGENCIA", e.clave());
        assertNull(e.tipoAlerta());
        assertTrue(ModelosCultivo.PLANTACIONES.esPerenne());
        assertEquals("PINA", ModelosCultivo.porClave("NO_EXISTE").clave());
        assertFalse(ModelosCultivo.estaImplementado("NO_EXISTE"));
    }

    @Test
    void parametrosFaltantesTomanElDefecto() {
        ParametrosTren p = ParametrosTren.de(java.util.Map.of("dias_fin_floracion", "90", "dias_fin_emergencia", "x"));
        assertEquals(90, p.finFloracion());
        assertEquals(ParametrosTren.DEFECTO.finEmergencia(), p.finEmergencia());
        assertEquals(ParametrosTren.DEFECTO.cosechaPostInduccion(), p.cosechaPostInduccion());
    }

    @Test
    void rotuloYGravedadDeLaAlerta() {
        assertEquals(AlertaTren.EN_RANGO, AlertaTren.rotulo(null, "LLENADO"));
        assertEquals("COSECHA RETRASADA", AlertaTren.rotulo("OBJETIVO", "PROXIMA_COSECHA"));
        assertEquals("OBJETIVO EN RIESGO", AlertaTren.rotulo("OBJETIVO", "PICO_VEGETATIVO"));
        assertEquals(AlertaTren.Gravedad.AVISO, AlertaTren.gravedad("AGRESIVO"));
        assertEquals(AlertaTren.Gravedad.RIESGO, AlertaTren.gravedad("INVIABLE"));
        assertEquals(AlertaTren.Gravedad.NINGUNA, AlertaTren.gravedad(null));
    }
}
