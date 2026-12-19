package mx.sicra.fx.variedades;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import mx.sicra.core.cultivos.Cultivo;
import mx.sicra.core.variedades.TipoVariedad;
import mx.sicra.core.variedades.UsosVariedad;
import mx.sicra.core.variedades.Variedad;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Formulario y modelo de la pantalla de Variedades, sin pantalla. */
class VariedadesModeloTest {

    final Cultivo pina = new Cultivo(1, "PIÑA", true);
    final Cultivo maiz = new Cultivo(2, "Maíz", false);
    final Variedad md2 = new Variedad(13, "MD2", 1, "PIÑA", TipoVariedad.VARIEDAD, null, null, 347);
    final Variedad cayena = new Variedad(14, "CAYENA LISA", 1, "PIÑA", TipoVariedad.VARIEDAD, null, null, 0);
    final Variedad precoz = new Variedad(15, "MAÍZ CICLO PRECOZ", 2, "Maíz", TipoVariedad.HIBRIDO, null, 90, 0);

    VariedadesModelo m;
    FormularioVariedad f;

    @BeforeEach
    void preparar() {
        m = new VariedadesModelo();
        f = m.formulario();
        f.catalogo().setAll(List.of(pina, maiz));
        f.existentes().setAll(List.of(md2, cayena, precoz));
    }

    @Test
    void altaValidaConElCultivoDelFiltro() {
        m.cultivoFiltroProperty().set(maiz);
        f.cargar(null, maiz);
        assertEquals(maiz, f.cultivoProperty().get());
        assertEquals(TipoVariedad.VARIEDAD, f.tipoProperty().get());
        assertFalse(m.puedeGuardarProperty().get());          // sin nombre
        assertEquals("", f.mensajeProperty().get());           // y sin regañar
        f.nombreProperty().set("dk-4050");
        f.diasProperty().set("120");
        assertEquals("", f.mensajeProperty().get());
        assertTrue(m.puedeGuardarProperty().get());
        assertEquals("DK-4050", f.datos().orElseThrow().nombre());
        assertEquals(120, f.datos().orElseThrow().diasAMadurez());
        assertEquals("Nueva variedad", m.tituloProperty().get());
    }

    @Test
    void repetidaEnElMismoCultivoPeroNoEnOtro() {
        f.cargar(null, pina);
        f.nombreProperty().set("md2");
        assertEquals("Ya existe la variedad MD2 en PIÑA.", f.mensajeProperty().get());
        assertFalse(m.puedeGuardarProperty().get());
        f.cultivoProperty().set(maiz);
        assertEquals("", f.mensajeProperty().get());
        assertTrue(m.puedeGuardarProperty().get());
    }

    @Test
    void erroresDeLasReglasDelServicio() {
        f.cargar(null, null);
        f.nombreProperty().set("X");
        assertTrue(f.mensajeProperty().get().contains("cultivo"));
        f.cultivoProperty().set(pina);
        f.diasProperty().set("0");
        assertTrue(f.mensajeProperty().get().contains("días"));
        f.diasProperty().set("");
        assertEquals("", f.mensajeProperty().get());
    }

    @Test
    void editarSoloGuardaSiCambiaYElCultivoSeFijaPorUso() {
        m.seleccionadoProperty().set(md2);
        assertEquals("MD2", f.nombreProperty().get());
        assertEquals(pina, f.cultivoProperty().get());
        assertEquals("Variedad MD2", m.tituloProperty().get());
        assertFalse(m.puedeGuardarProperty().get());                  // sin cambios
        assertTrue(f.cultivoBloqueadoProperty().get());               // aún no se sabe quién la usa
        assertEquals("Consultando dónde se usa…", m.textoUsos());

        m.usosProperty().set(new UsosVariedad(347, 0, 40));
        assertTrue(f.cultivoBloqueadoProperty().get());
        assertEquals("Fijo: la usan 347 melgas.", m.motivoCultivoFijoProperty().get());
        assertEquals("La usan 347 melgas y 40 programas nutricionales.", m.textoUsos());

        f.obtentorProperty().set("Del Monte");
        assertTrue(m.puedeGuardarProperty().get());
        assertEquals(0, m.programasARenombrar());                     // el nombre no cambió
        f.nombreProperty().set("MD-2");
        assertEquals(40, m.programasARenombrar());
        f.nombreProperty().set("CAYENA LISA");                        // el de otra variedad
        assertFalse(m.puedeGuardarProperty().get());
    }

    @Test
    void libreSePuedeCambiarDeCultivoYBorrar() {
        m.seleccionadoProperty().set(cayena);
        m.usosProperty().set(new UsosVariedad(0, 0, 0));
        assertFalse(f.cultivoBloqueadoProperty().get());
        assertEquals("", m.motivoCultivoFijoProperty().get());
        assertEquals("Sin uso: se puede borrar.", m.textoUsos());
        assertTrue(m.puedeBorrarProperty().get());
        m.ocupadoProperty().set(true);
        assertFalse(m.puedeBorrarProperty().get());
    }

    @Test
    void alDeseleccionarQuedaUnaAltaConElCultivoDelFiltro() {
        m.cultivoFiltroProperty().set(pina);
        m.seleccionadoProperty().set(precoz);
        assertEquals("90", f.diasProperty().get());
        m.seleccionadoProperty().set(null);
        assertEquals("", f.nombreProperty().get());
        assertEquals("", f.diasProperty().get());
        assertEquals(pina, f.cultivoProperty().get());
        assertNull(f.originalProperty().get());
        assertFalse(f.cultivoBloqueadoProperty().get());
    }
}
