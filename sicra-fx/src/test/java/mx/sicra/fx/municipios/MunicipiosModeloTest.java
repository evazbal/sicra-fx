package mx.sicra.fx.municipios;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import mx.sicra.core.municipios.Estado;
import mx.sicra.core.municipios.Municipio;
import mx.sicra.core.municipios.UsosMunicipio;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Formulario y modelo de la pantalla de Municipios, sin pantalla. */
class MunicipiosModeloTest {

    final Estado ver = new Estado(30, "Veracruz", "Ver.");
    final Estado oax = new Estado(20, "Oaxaca", "Oax.");
    final Estado qroo = new Estado(23, "Quintana Roo", "Q. Roo");
    final Municipio isla = new Municipio(17, "ISLA", 30, "Veracruz", "Ver.", new UsosMunicipio(19, 32, 2, 1));
    final Municipio loma = new Municipio(23, "LOMA BONITA", 20, "Oaxaca", "Oax.", new UsosMunicipio(0, 2, 0, 0));
    final Municipio hueyapan = new Municipio(18, "HUEYAPAN DE OCAMPO", null, null, null, new UsosMunicipio(0, 176, 0, 0));
    final Municipio benito = new Municipio(40, "BENITO JUÁREZ", 23, "Quintana Roo", "Q. Roo", UsosMunicipio.NINGUNO);

    MunicipiosModelo m;
    FormularioMunicipio f;

    @BeforeEach
    void preparar() {
        m = new MunicipiosModelo();
        f = m.formulario();
        f.estados().setAll(List.of(ver, oax, qroo));
        f.existentes().setAll(List.of(isla, loma, hueyapan, benito));
    }

    @Test
    void altaConElEstadoDelFiltro() {
        m.estadoFiltroProperty().set(oax);
        f.cargar(null, m.estadoParaNuevo());
        assertEquals(oax, f.estadoProperty().get());
        assertFalse(m.puedeGuardarProperty().get());
        assertEquals("", f.mensajeProperty().get());
        f.nombreProperty().set("tuxtepec");
        assertTrue(m.puedeGuardarProperty().get());
        assertEquals("TUXTEPEC", f.datos().orElseThrow().nombre());
        assertEquals("Nuevo municipio", m.tituloProperty().get());
    }

    @Test
    void sinEstadoElegidoNoGuarda() {
        f.cargar(null, null);
        f.nombreProperty().set("TUXTEPEC");
        assertEquals("Elija el estado del municipio.", f.mensajeProperty().get());
        assertFalse(m.puedeGuardarProperty().get());
    }

    @Test
    void repetidoEnElEstadoSinAcentosPeroNoEnOtro() {
        f.cargar(null, qroo);
        f.nombreProperty().set("benito juarez");
        assertEquals("Ya existe el municipio BENITO JUÁREZ en Quintana Roo.", f.mensajeProperty().get());
        assertFalse(m.puedeGuardarProperty().get());
        f.estadoProperty().set(ver);
        assertEquals("", f.mensajeProperty().get());
        assertTrue(m.puedeGuardarProperty().get());
    }

    @Test
    void editarCargaDatosYSoloGuardaSiCambia() {
        m.seleccionadoProperty().set(isla);
        assertEquals("ISLA", f.nombreProperty().get());
        assertEquals(ver, f.estadoProperty().get());
        assertEquals("ISLA, Ver.", m.tituloProperty().get());
        assertEquals("Lo usan 19 predios, 32 empleados, 2 contratos de renta y 1 estación climática.",
                m.textoUsosProperty().get());
        assertFalse(m.puedeGuardarProperty().get());
        f.nombreProperty().set("isla");
        assertFalse(m.puedeGuardarProperty().get());       // misma en minúsculas: sin cambio
        f.nombreProperty().set("ISLA NUEVA");
        assertTrue(m.puedeGuardarProperty().get());
    }

    @Test
    void sinEstadoPideCompletarlo() {
        m.seleccionadoProperty().set(hueyapan);
        assertNull(f.estadoProperty().get());
        assertEquals("HUEYAPAN DE OCAMPO", m.tituloProperty().get());
        assertTrue(m.textoUsosProperty().get().startsWith("Falta el estado"));
        assertFalse(m.puedeGuardarProperty().get());       // falta el estado
        f.estadoProperty().set(ver);
        assertTrue(m.puedeGuardarProperty().get());
    }

    @Test
    void filtroPorEstadoYSinEstado() {
        assertTrue(m.pasaFiltro(isla) && m.pasaFiltro(hueyapan));          // Todos
        m.estadoFiltroProperty().set(MunicipiosModelo.SIN_ESTADO);
        assertTrue(m.pasaFiltro(hueyapan));
        assertFalse(m.pasaFiltro(isla));
        assertNull(m.estadoParaNuevo());
        m.estadoFiltroProperty().set(ver);
        assertTrue(m.pasaFiltro(isla));
        assertFalse(m.pasaFiltro(loma));
        assertEquals(ver, m.estadoParaNuevo());
    }

    @Test
    void sinUsoSePuedeBorrarYOcupadoDeshabilita() {
        m.seleccionadoProperty().set(benito);
        assertEquals("Sin uso: se puede borrar.", m.textoUsosProperty().get());
        assertTrue(m.puedeBorrarProperty().get());
        m.ocupadoProperty().set(true);
        assertFalse(m.puedeBorrarProperty().get());
    }
}
