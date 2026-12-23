package mx.sicra.core.flujo;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.sql.Connection;
import java.sql.ResultSet;
import java.time.LocalDate;
import java.util.List;
import mx.sicra.core.datos.PoolConexiones;
import mx.sicra.core.flujo.FlujoEfectivoDAO.Escenario;
import mx.sicra.core.flujo.FlujoEfectivoDAO.SiembraPlaneada;
import mx.sicra.core.flujo.FlujoEfectivoLogica.CosechaEstimada;
import mx.sicra.core.flujo.FlujoEfectivoLogica.MovimientoManual;
import mx.sicra.core.flujo.FlujoEfectivoLogica.Recurrencia;
import mx.sicra.core.flujo.GuardadoFlujo.Cambio;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** Guardar solo lo cambiado y no pisar lo cambiado en otra ventana. Las de base: LOCAL y revertidas. */
class GuardadoFlujoTest {

    Connection c;

    @AfterEach
    void revertir() throws Exception {
        if (c != null) {
            c.rollback();
            c.setAutoCommit(true);
            c.close();
            PoolConexiones.cerrar();
        }
    }

    private void abrir() throws Exception {
        String host = System.getProperty("sicra.prueba.host");
        assumeTrue(host != null && !host.isBlank(), "sin -Dsicra.prueba.host: se omite la prueba con servidor");
        PoolConexiones.asegurar(host);
        c = PoolConexiones.obtenerConexion();
        c.setAutoCommit(false);
    }

    private int uno(String sql) throws Exception {
        try (ResultSet rs = c.createStatement().executeQuery(sql)) {
            return rs.next() ? rs.getInt(1) : 0;
        }
    }

    private int escenario() throws Exception {
        Escenario e = new Escenario();
        e.nombre = "PRUEBA GUARDADO";
        e.idEmpresa = uno("SELECT MIN(idEmpresa) FROM empresas");
        e.periodicidad = "MENSUAL";
        e.fechaInicio = LocalDate.of(2026, 1, 1);
        e.fechaFin = LocalDate.of(2026, 12, 31);
        e.proyeccionGastoModo = "NINGUNO";
        return FlujoEfectivoDAO.guardarEscenario(e, c);
    }

    // ------------------------------------------------------------------ sin base

    @Test
    void comparaA4DecimalesYSoloLoCapturable() {
        CosechaEstimada a = new CosechaEstimada();
        a.precioPorUnidad = 9;
        a.rendimientoPorPlanta = 2;
        CosechaEstimada b = GuardadoFlujo.copia(a);
        b.plantas = 999;                      // derivado: no cuenta
        b.precioPorUnidad = 9.00001;          // más allá de la escala de la columna
        assertTrue(GuardadoFlujo.iguales(a, b));
        b.precioPorUnidad = 9.5;
        assertFalse(GuardadoFlujo.iguales(a, b));
        b.precioPorUnidad = 9;
        a.mermaPct = 12.345;                  // capturado con 3 decimales…
        b.mermaPct = 12.35;                   // …y la base lo guardó a 2: no es un cambio ajeno
        assertTrue(GuardadoFlujo.iguales(a, b));

        SiembraPlaneada s = new SiembraPlaneada();
        s.identificacion = null;
        SiembraPlaneada t = GuardadoFlujo.copia(s);
        t.identificacion = " ";
        assertTrue(GuardadoFlujo.iguales(s, t), "vacío y nulo son lo mismo");
        t.idProtocolo = 3;
        assertFalse(GuardadoFlujo.iguales(s, t));
    }

    // ------------------------------------------------------------------ con base

    @Test
    void cosechaCambiadaEnOtraVentanaNoSePisa() throws Exception {
        abrir();
        int esc = escenario();
        FlujoEfectivoDAO.sincronizarCosechas(esc, 0, 0, c);
        List<CosechaEstimada> l = FlujoEfectivoDAO.listarCosechas(esc, c);
        assumeTrue(l.size() >= 2, "sin melgas pendientes de cosecha");

        // Lo que leyó esta ventana
        CosechaEstimada a = l.get(0), b = l.get(1);
        CosechaEstimada origA = GuardadoFlujo.copia(a), origB = GuardadoFlujo.copia(b);

        // Otra ventana cambia el precio de A y lo graba
        CosechaEstimada otra = GuardadoFlujo.copia(a);
        otra.precioPorUnidad = 33;
        FlujoEfectivoDAO.guardarCosecha(otra, c);

        // Esta ventana captura precio en A y en B
        a.precioPorUnidad = 9;
        b.precioPorUnidad = 9;
        var r = GuardadoFlujo.cosechas(esc, List.of(new Cambio<>(origA, a), new Cambio<>(origB, b)), c);

        assertEquals(1, r.guardados());
        assertEquals(List.of(a), r.enConflicto(), "A cambió en otra ventana");
        var hoy = FlujoEfectivoDAO.listarCosechas(esc, c);
        assertEquals(33, hoy.stream().filter(x -> x.id == a.id).findFirst().orElseThrow().precioPorUnidad, 1e-9,
                "no se pisó lo de la otra ventana");
        assertEquals(9, hoy.stream().filter(x -> x.id == b.id).findFirst().orElseThrow().precioPorUnidad, 1e-9);
    }

    @Test
    void movimientosAltaCambioYBajaConConflicto() throws Exception {
        abrir();
        int idEmpresa = uno("SELECT MIN(idEmpresa) FROM empresas");
        var conceptos = FlujoEfectivoDAO.listarConceptos(c);
        assumeTrue(idEmpresa > 0 && !conceptos.isEmpty(), "sin empresa o conceptos");

        MovimientoManual alta = new MovimientoManual();
        alta.idEmpresa = idEmpresa;
        alta.idConcepto = conceptos.get(0).id;
        alta.monto = 100;
        alta.fecha = LocalDate.of(2099, 1, 1);
        alta.recurrencia = Recurrencia.UNICA;
        var r = GuardadoFlujo.movimientos(idEmpresa, List.of(new Cambio<>(null, alta)), List.of(), c);
        assertEquals(1, r.guardados());
        assertTrue(alta.id > 0, "la alta recibe su id");

        // Cambio normal
        MovimientoManual orig = GuardadoFlujo.copia(alta);
        alta.monto = 150;
        r = GuardadoFlujo.movimientos(idEmpresa, List.of(new Cambio<>(orig, alta)), List.of(), c);
        assertTrue(r.sinConflictos());

        // Otra ventana lo cambia; esta ventana intenta quitarlo con lo que leyó (150): no se quita
        MovimientoManual leido = GuardadoFlujo.copia(alta);
        MovimientoManual otra = GuardadoFlujo.copia(alta);
        otra.monto = 999;
        FlujoEfectivoDAO.guardarMovimientoEmpresa(otra, c);
        r = GuardadoFlujo.movimientos(idEmpresa, List.of(), List.of(leido), c);
        assertEquals(0, r.quitados());
        assertEquals(1, r.enConflicto().size());
        assertTrue(FlujoEfectivoDAO.listarMovimientosEmpresa(idEmpresa, false, c).stream().anyMatch(m -> m.id == alta.id));
    }

    @Test
    void siembraAltaYBaja() throws Exception {
        abrir();
        int esc = escenario();
        SiembraPlaneada s = new SiembraPlaneada();
        s.idCultivo = uno("SELECT MIN(idCultivo) FROM cat_cultivo");
        s.identificacion = "PRUEBA";
        s.fechaSiembra = LocalDate.of(2026, 3, 1);
        var r = GuardadoFlujo.siembras(esc, List.of(new Cambio<>(null, s)), List.of(), c);
        assertEquals(1, r.guardados());
        assertEquals(1, FlujoEfectivoDAO.listarSiembras(esc, c).size());

        r = GuardadoFlujo.siembras(esc, List.of(), List.of(GuardadoFlujo.copia(s)), c);
        assertEquals(1, r.quitados());
        assertTrue(FlujoEfectivoDAO.listarSiembras(esc, c).isEmpty());
    }
}
