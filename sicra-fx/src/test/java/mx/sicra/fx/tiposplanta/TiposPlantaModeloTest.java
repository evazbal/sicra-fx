package mx.sicra.fx.tiposplanta;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import mx.sicra.core.cultivos.Cultivo;
import mx.sicra.core.tiposplanta.TipoPlanta;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Formulario y modelo de la pantalla de Tipos de planta, sin pantalla. */
class TiposPlantaModeloTest {

    final Cultivo pina = new Cultivo(1, "PIÑA", true);
    final Cultivo banano = new Cultivo(3, "Banano", true);
    final TipoPlanta clavoChico = new TipoPlanta(3, "CLAVO CHICO", 1, "PIÑA", null, 28);
    final TipoPlanta corona = new TipoPlanta(9, "CORONA CHICA", 1, "PIÑA", 180.5, 0);
    final TipoPlanta hijoAgua = new TipoPlanta(15, "HIJO DE AGUA", 3, "Banano", null, 0);

    TiposPlantaModelo m;
    FormularioTipoPlanta f;

    @BeforeEach
    void preparar() {
        m = new TiposPlantaModelo();
        f = m.formulario();
        f.catalogo().setAll(List.of(pina, banano));
        f.existentes().setAll(List.of(clavoChico, corona, hijoAgua));
    }

    @Test
    void altaValidaConElCultivoDelFiltro() {
        m.cultivoFiltroProperty().set(banano);
        f.cargar(null, banano);
        assertEquals(banano, f.cultivoProperty().get());
        assertFalse(m.puedeGuardarProperty().get());          // sin nombre
        assertEquals("", f.mensajeProperty().get());           // y sin regañar
        f.nombreProperty().set("hijo espada");
        f.pesoProperty().set("1250.5");
        assertEquals("", f.mensajeProperty().get());
        assertTrue(m.puedeGuardarProperty().get());
        assertEquals("HIJO ESPADA", f.datos().orElseThrow().nombre());
        assertEquals(1250.5, f.datos().orElseThrow().pesoMedio());
        assertEquals("Nuevo material de siembra", m.tituloProperty().get());
    }

    @Test
    void pesoVacioEsValidoYCeroNo() {
        f.cargar(null, pina);
        f.nombreProperty().set("GALLO GRANDE");
        assertTrue(m.puedeGuardarProperty().get());
        assertNull(f.datos().orElseThrow().pesoMedio());
        f.pesoProperty().set("0");
        assertTrue(f.mensajeProperty().get().startsWith("El peso medio debe ser mayor que 0"));
        assertFalse(m.puedeGuardarProperty().get());
        f.pesoProperty().set(".");                             // a medio escribir = vacío
        assertTrue(m.puedeGuardarProperty().get());
    }

    @Test
    void repetidoEnElMismoCultivoPeroNoEnOtro() {
        f.cargar(null, pina);
        f.nombreProperty().set("clavo chico");
        assertEquals("Ya existe el material CLAVO CHICO en PIÑA.", f.mensajeProperty().get());
        assertFalse(m.puedeGuardarProperty().get());
        f.cultivoProperty().set(banano);
        assertEquals("", f.mensajeProperty().get());
        assertTrue(m.puedeGuardarProperty().get());
    }

    @Test
    void editarCargaLosDatosYSoloGuardaSiCambia() {
        m.seleccionadoProperty().set(corona);
        assertEquals("CORONA CHICA", f.nombreProperty().get());
        assertEquals("180.50", f.pesoProperty().get());
        assertEquals(pina, f.cultivoProperty().get());
        assertEquals("CORONA CHICA", m.tituloProperty().get());
        assertFalse(m.puedeGuardarProperty().get());           // sin cambios
        f.nombreProperty().set("corona chica");                // misma, en minúsculas: no es cambio
        assertFalse(m.puedeGuardarProperty().get());
        f.pesoProperty().set("190");
        assertTrue(m.puedeGuardarProperty().get());
        f.nombreProperty().set("CORONA CHICA");                // su propio nombre no es "repetido"
        assertEquals("", f.mensajeProperty().get());
    }

    @Test
    void cultivoFijoMientrasSeConsultaYSiHayMelgas() {
        m.seleccionadoProperty().set(clavoChico);
        assertTrue(f.cultivoBloqueadoProperty().get());        // aún no se sabe
        assertEquals("Consultando dónde se usa…", m.textoUsos());
        m.melgasProperty().set(28);
        assertTrue(f.cultivoBloqueadoProperty().get());
        assertEquals("Fijo: lo usan 28 melgas.", m.motivoCultivoFijoProperty().get());
        assertEquals("Lo usan 28 melgas.", m.textoUsos());

        m.seleccionadoProperty().set(corona);
        m.melgasProperty().set(0);
        assertFalse(f.cultivoBloqueadoProperty().get());
        assertEquals("", m.motivoCultivoFijoProperty().get());
        assertEquals("Sin uso: se puede borrar.", m.textoUsos());

        m.seleccionadoProperty().set(null);
        assertFalse(f.cultivoBloqueadoProperty().get());
        assertFalse(m.puedeBorrarProperty().get());
    }

    @Test
    void materialDeUnCultivoFueraDelComboConservaSuCultivo() {
        TipoPlanta deMaiz = new TipoPlanta(40, "SEMILLA", 2, "Maíz", null, 0);
        m.seleccionadoProperty().set(deMaiz);
        assertEquals(2, f.cultivoProperty().get().id());
        assertEquals("Maíz", f.cultivoProperty().get().nombre());
        assertFalse(m.puedeGuardarProperty().get());           // sin cambios: no se fuerza otro cultivo
    }

    @Test
    void ocupadoDeshabilitaGuardarYBorrar() {
        m.seleccionadoProperty().set(corona);
        f.pesoProperty().set("200");
        assertTrue(m.puedeGuardarProperty().get());
        assertTrue(m.puedeBorrarProperty().get());
        m.ocupadoProperty().set(true);
        assertFalse(m.puedeGuardarProperty().get());
        assertFalse(m.puedeBorrarProperty().get());
    }
}
