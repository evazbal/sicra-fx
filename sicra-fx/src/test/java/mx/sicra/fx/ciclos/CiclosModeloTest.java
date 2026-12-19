package mx.sicra.fx.ciclos;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import mx.sicra.core.ciclos.Ciclo;
import mx.sicra.core.ciclos.UsosCiclo;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class CiclosModeloTest {

    private final Ciclo c2627 = new Ciclo(1, "2026-2027", 9, 9, 81.8);
    private final Ciclo c2527 = new Ciclo(2, "2025-2027", 0, 0, 0);
    private CiclosModelo m;

    @BeforeEach
    void preparar() {
        m = new CiclosModelo();
        m.ciclos().setAll(List.of(c2627, c2527));
    }

    @Test
    void nuevoCicloValidoSePuedeGuardar() {
        m.nombreProperty().set("2027-2028");
        assertEquals("", m.mensajeProperty().get());
        assertTrue(m.puedeGuardarProperty().get());
        assertEquals("Nuevo ciclo", m.tituloProperty().get());
    }

    @Test
    void aMediaCapturaNoReganiaNiDejaGuardar() {
        m.nombreProperty().set("2027-20");
        assertEquals("", m.mensajeProperty().get());
        assertFalse(m.puedeGuardarProperty().get());
    }

    @Test
    void aniosInvalidosYDuplicadosSeExplican() {
        m.nombreProperty().set("2027-2030");
        assertTrue(m.mensajeProperty().get().contains("2027-2028 o 2027-2029"));
        assertFalse(m.puedeGuardarProperty().get());
        m.nombreProperty().set("2026-2027");
        assertEquals("El ciclo 2026-2027 ya existe.", m.mensajeProperty().get());
        assertFalse(m.puedeGuardarProperty().get());
    }

    @Test
    void alSeleccionarSeEditaSuNombreYSoloGuardaSiCambia() {
        m.seleccionadoProperty().set(c2627);
        assertEquals("2026-2027", m.nombreProperty().get());
        assertEquals("Ciclo 2026-2027", m.tituloProperty().get());
        assertEquals("", m.mensajeProperty().get());        // su propio nombre no es "duplicado"
        assertFalse(m.puedeGuardarProperty().get());        // sin cambios
        m.nombreProperty().set("2026-2028");
        assertTrue(m.puedeGuardarProperty().get());
        assertTrue(m.renombraCicloConLotes());
        m.nombreProperty().set("2025-2027");                 // el nombre de OTRO ciclo
        assertFalse(m.puedeGuardarProperty().get());
    }

    @Test
    void ocupadoBloqueaAcciones() {
        m.seleccionadoProperty().set(c2527);
        m.nombreProperty().set("2025-2026");
        assertTrue(m.puedeGuardarProperty().get());
        assertTrue(m.puedeBorrarProperty().get());
        m.ocupadoProperty().set(true);
        assertFalse(m.puedeGuardarProperty().get());
        assertFalse(m.puedeBorrarProperty().get());
    }

    @Test
    void textoDeUsos() {
        assertEquals("", m.textoUsos());
        m.seleccionadoProperty().set(c2627);
        assertEquals("Consultando dónde se usa…", m.textoUsos());
        m.usosProperty().set(new UsosCiclo(9, 2, 0, 0, 0));
        assertEquals("Lo usan 9 lotes y 2 salidas de almacén.", m.textoUsos());
        m.seleccionadoProperty().set(c2527);                  // cambiar de ciclo olvida los usos anteriores
        assertEquals("Consultando dónde se usa…", m.textoUsos());
        m.usosProperty().set(new UsosCiclo(0, 0, 0, 0, 0));
        assertEquals("Sin uso: se puede borrar.", m.textoUsos());
        assertFalse(m.renombraCicloConLotes());
    }
}
