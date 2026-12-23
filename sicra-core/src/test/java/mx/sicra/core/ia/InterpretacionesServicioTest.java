package mx.sicra.core.ia;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import mx.sicra.core.servicio.ErrorNegocio;
import org.junit.jupiter.api.Test;

class InterpretacionesServicioTest {

    static final Clock RELOJ = Clock.fixed(Instant.parse("2026-12-23T16:30:45.123Z"), ZoneId.of("America/Mexico_City"));

    static class Falso implements InterpretacionesRepositorio {
        final List<InterpretacionGuardada> filas = new ArrayList<>();

        @Override public List<InterpretacionGuardada> historial(TipoInterpretacion t, int id) {
            return filas;
        }
        @Override public int guardar(TipoInterpretacion t, int id, InterpretacionGuardada n) {
            filas.add(0, n);
            return 77;
        }
    }

    static InterpretacionGuardada g(int id, String modelo, String base, String texto) {
        return new InterpretacionGuardada(id, LocalDateTime.of(2026, 12, 20, 9, 5), modelo, base, texto, null, null);
    }

    @Test
    void guardaConLaHoraDeLaAplicacion() throws Exception {
        Falso f = new Falso();
        InterpretacionGuardada r = new InterpretacionesServicio(f, RELOJ)
                .guardar(TipoInterpretacion.FOLIAR, 5, "m1", "base", "texto", "foliar_dop", 2);
        assertEquals(77, r.id());
        assertEquals(LocalDateTime.of(2026, 12, 23, 10, 30, 45), r.fecha());   // hora local, sin nanos
        assertEquals(LocalDateTime.of(2026, 12, 23, 10, 30, 45), f.filas.get(0).fecha());
        assertThrows(ErrorNegocio.class, () -> new InterpretacionesServicio(f, RELOJ)
                .guardar(TipoInterpretacion.FOLIAR, 5, "m1", "base", "  ", null, null));
        assertThrows(ErrorNegocio.class, () -> InterpretacionesServicio.exigirDiagnostico(" "));
    }

    @Test
    void avisaSoloSiElDiagnosticoEsElMismo() {
        List<InterpretacionGuardada> h = List.of(g(3, "m1", "base", "t"));
        assertTrue(InterpretacionesServicio.avisoRepetida(h, "otra base", "m1").isEmpty());
        assertTrue(InterpretacionesServicio.avisoRepetida(List.of(), "base", "m1").isEmpty());
        String mismo = InterpretacionesServicio.avisoRepetida(h, "base", "m1").orElseThrow();
        assertTrue(mismo.contains("con el modelo m1, generada el 20/12/2026 09:05"), mismo);
        String otro = InterpretacionesServicio.avisoRepetida(h, "base", "m2").orElseThrow();
        assertTrue(otro.contains("Vas a generarla ahora con el modelo m2"), otro);
    }

    @Test
    void soloLaGuardadaEnPantallaSePuedeVerificar() {
        InterpretacionGuardada s = g(9, "m", "b", "Línea 1\r\nLínea 2\n");
        assertEquals(9, InterpretacionesServicio.idEnPantalla(s, "  Línea 1\nLínea 2"));
        assertEquals(0, InterpretacionesServicio.idEnPantalla(s, "Línea 1\nLínea 2 editada"));
        assertEquals(0, InterpretacionesServicio.idEnPantalla(null, "x"));
        assertEquals(TextoIA.huella("a\r\nb "), TextoIA.huella("a\nb"));
    }

    @Test
    void etiquetaDelHistorial() {
        assertEquals("20/12/2026 09:05  (m1)", g(1, "m1", "", "").etiqueta());
        InterpretacionGuardada v = new InterpretacionGuardada(1, LocalDateTime.of(2026, 12, 20, 9, 5), "m1", "", "",
                "foliar_dop", 2);
        assertEquals("20/12/2026 09:05  (m1) · prompt foliar_dop v2", v.etiqueta());
        InterpretacionGuardada p = new InterpretacionGuardada(1, null, "m1", "", "", "foliar_dop", 0);
        assertEquals(" · prompt foliar_dop (predeterminado)", p.etiquetaPrompt());
    }

    @Test
    void documentoPorTipo() {
        DocumentoInterpretacion s = DocumentoInterpretacion.de(TipoInterpretacion.SUELO, "PIÑA MD2", "", "AGR", 12);
        assertEquals("INTERPRETACIÓN DE IA - SUELO (PRE-SIEMBRA)", s.titulo());
        assertEquals("Cultivo: PIÑA MD2  |  Análisis de suelo N° 12", s.subtitulo());
        assertEquals("Interpretacion_IA_Suelo_PIÑA_MD2_12.pdf", s.nombreArchivo());
        assertEquals("Interpretacion_IA_Suelo_PIÑA_MD2_12_con_Suelo.pdf",
                s.nombreConDocumento(TipoInterpretacion.SUELO));
        DocumentoInterpretacion a = DocumentoInterpretacion.de(TipoInterpretacion.APLICACION, "", "Programa: P1",
                "AGR", 850);
        assertEquals("Programa: P1  |  ID Aplicación: 850", a.subtitulo());
        assertEquals("SiCRA - Interpretación de IA", a.tituloVisor());
        DocumentoInterpretacion al = DocumentoInterpretacion.de(TipoInterpretacion.ALERTAS, "PIÑA", "", "AGR", 1);
        assertEquals("Empresa: AGR  |  Corte unificado de alertas de campo", al.subtitulo());
        assertEquals("Incluir Alertas", TipoInterpretacion.de("alertas").etiquetaIncluir());
    }
}
