package mx.sicra.core.ia.verificacion;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.util.List;
import mx.sicra.core.ia.TextoIA;
import org.junit.jupiter.api.Test;

class VerificacionGuardadaTest {

    static VerificacionGuardada jev() {
        VerificacionGuardada r = new VerificacionGuardada();
        r.id = 7;
        r.tipoCaso = "APLICACION";
        r.idInterpretacion = 12;
        r.anotacion = "VERIFICADO_INDEPENDIENTE";
        r.backend = "TYPESAFE";
        r.modelo = "m-aud";
        r.preguntas = 3;
        r.respuestas = 3;
        r.marcas = 2;
        r.costoUsd = 0.0012;
        r.detalle = "{\"parrafo_2\":{\"tipo\":\"verdad\",\"probabilidad\":0.91,\"marcada\":true},"
                + "\"base_de_conclusion\":{\"tipo\":\"opcion\",\"opcion\":\"parcial_en_ese_punto\",\"marcada\":false},"
                + "\"sustento_global\":{\"tipo\":\"escala\",\"nivel\":2,\"marcada\":true}}";
        r.hallazgosPayload = "[{\"tipo\":\"CIFRA\",\"gravedad\":\"GRAVE\",\"seccion\":\"S2\",\"fragmento\":\"12 ppm\"},"
                + "{\"tipo\":\"UNIDAD\",\"gravedad\":\"LEVE\",\"seccion\":\"S1\",\"fragmento\":\"kg\"}]";
        r.huella = TextoIA.huella("texto juzgado");
        return r;
    }

    @Test
    void casosConAplicacionYDesconocidoEnCrudo() {
        assertEquals("Aplicación", CasoVerificacion.etiquetaDe("APLICACION"));
        assertEquals("Tren de seguimiento", CasoVerificacion.etiquetaDe("TREN"));
        assertEquals("OTRO", CasoVerificacion.etiquetaDe("OTRO"));
        assertEquals(6, CasoVerificacion.values().length);
    }

    @Test
    void redaccionDelVeredicto() {
        VerificacionGuardada r = jev();
        assertEquals("Verificado por auditor independiente (m-aud) · 3/3 respuestas · 2 observaciones · 0.001200 USD",
                r.resumen());
        assertEquals("Verificado (auditor independiente)", r.estadoLegible());
        assertEquals(List.of("Párrafo 2 — probabilidad 0.91",
                "Sustento global — nivel 2 (sustento débil: en algún punto afirma algo que el registro no permite sostener)"),
                r.preguntasMarcadas());
        List<String> rep = r.lineasReporte();
        assertEquals("Verificación de la interpretación: auditor independiente Jev (TypeSafe) · modelo m-aud", rep.get(0));
        assertEquals("Contestó 3 de 3 preguntas · 2 observaciones", rep.get(1));
        assertEquals("Se revisó también el texto que recibió el asesor: 2 hallazgo(s), 1 grave(s) (el detalle está en el sistema).",
                rep.get(2));
        List<String> ficha = r.fichaLineas();
        assertTrue(ficha.contains("DÓNDE HUBO PROBLEMA (LO QUE MARCÓ EL AUDITOR)"));
        assertTrue(ficha.contains("  - Base de la conclusión: opción 'parcial_en_ese_punto'"), ficha.toString());
        assertTrue(r.correspondeA("texto juzgado\r\n"));
        assertTrue(!r.correspondeA("otro texto"));
    }

    @Test
    void sinVerificarYTotales() {
        VerificacionGuardada s = new VerificacionGuardada();
        s.anotacion = "SIN_VERIFICAR";
        s.motivo = "sin llave";
        assertEquals("Sin verificación independiente: sin llave", s.resumen());
        assertEquals(List.of("Verificación de la interpretación: sin verificación independiente — sin llave"),
                s.lineasReporte());
        assertEquals("2 verificaciones · 3 de 3 preguntas contestadas · 2 observaciones · 1 sin verificar · costo 0.001200 USD",
                TotalesVerificaciones.de(List.of(jev(), s)).resumen());
        FiltroVerificaciones f = new FiltroVerificaciones();
        f.tipoCaso = "APLICACION";
        f.fechaDesde = LocalDate.of(2026, 12, 1);
        f.soloConObservaciones = true;
        assertEquals("Filtros — caso: Aplicación  ·  desde 01-12-2026  ·  sólo con observaciones", f.descripcion());
    }
}
