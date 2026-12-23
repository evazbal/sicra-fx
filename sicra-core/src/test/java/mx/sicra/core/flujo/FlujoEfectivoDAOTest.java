package mx.sicra.core.flujo;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.time.LocalDate;
import mx.sicra.core.datos.PoolConexiones;
import mx.sicra.core.flujo.FlujoEfectivoDAO.Escenario;
import mx.sicra.core.flujo.FlujoEfectivoLogica.MovimientoManual;
import mx.sicra.core.flujo.FlujoEfectivoLogica.Recurrencia;
import mx.sicra.core.insumos.precios.PrecioVigente;
import mx.sicra.core.lotes.ReglasLotes;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** El flujo contra la base LOCAL, en una transacción que se revierte. */
class FlujoEfectivoDAOTest {

    Connection c;

    @BeforeEach
    void abrir() throws Exception {
        String host = System.getProperty("sicra.prueba.host");
        assumeTrue(host != null && !host.isBlank(), "sin -Dsicra.prueba.host: se omite la prueba con servidor");
        PoolConexiones.asegurar(host);
        c = PoolConexiones.obtenerConexion();
        c.setAutoCommit(false);
    }

    @AfterEach
    void revertir() throws Exception {
        if (c != null) {
            c.rollback();
            c.setAutoCommit(true);
            c.close();
        }
        PoolConexiones.cerrar();
    }

    private int uno(String sql) throws Exception {
        try (ResultSet rs = c.createStatement().executeQuery(sql)) {
            return rs.next() ? rs.getInt(1) : 0;
        }
    }

    @Test
    void precioVigenteEsElDeFechaMasReciente() throws Exception {
        int idInsumo = uno("SELECT MIN(idInsumos) FROM insumos");
        assumeTrue(idInsumo > 0, "sin insumos");
        try (PreparedStatement ps = c.prepareStatement("INSERT INTO precioinsumos (idInsumos, fecha, precio) VALUES (?,?,?)")) {
            ps.setInt(1, idInsumo); ps.setDate(2, Date.valueOf("2099-01-02")); ps.setDouble(3, 111); ps.executeUpdate();
            ps.setInt(1, idInsumo); ps.setDate(2, Date.valueOf("2099-01-01")); ps.setDouble(3, 222); ps.executeUpdate();
        }
        try (ResultSet rs = c.createStatement().executeQuery(
                "SELECT precio FROM (" + PrecioVigente.tabla() + ") v WHERE v.idInsumos = " + idInsumo)) {
            assertTrue(rs.next());
            assertEquals(111, rs.getDouble(1), 1e-6, "el capturado después pero con fecha anterior no manda");
            assertFalse(rs.next(), "un solo precio vigente por insumo");
        }
        assertEquals(uno("SELECT COUNT(DISTINCT idInsumos) FROM precioinsumos"),
                uno("SELECT COUNT(*) FROM (" + PrecioVigente.tabla() + ") v"));
    }

    @Test
    void cosechaProyectadaSqlYJavaCoinciden() throws Exception {
        int ddtif = FlujoEfectivoDAO.diasCosechaPostInduccion();
        String sql = "SELECT m.FechaCosechaObjetivo, m.FechaInduccionObjetivo, m.fechaSiembra, l.CicloObjetivoDias, "
                + "l.FechaInduccionObjetivo, l.FechaCosechaObjetivo, " + ReglasLotes.sqlCosechaProyectada("m", "l", ddtif)
                + " FROM melgas m JOIN lotes l ON l.idLote = m.idLote";
        int n = 0;
        try (ResultSet rs = c.createStatement().executeQuery(sql)) {
            while (rs.next()) {
                Object ciclo = rs.getObject(4);
                var java = ReglasLotes.cosechaProyectada(f(rs, 1), f(rs, 2), f(rs, 3),
                        ciclo == null ? null : ((Number) ciclo).intValue(), f(rs, 5), f(rs, 6), ddtif);
                assertEquals(f(rs, 7), java.fecha(), "melga #" + n);
                n++;
            }
        }
        assumeTrue(n > 0, "sin melgas");
    }

    private static LocalDate f(ResultSet rs, int i) throws Exception {
        Date d = rs.getDate(i);
        return d == null ? null : d.toLocalDate();
    }

    @Test
    void escenarioMovimientoYFlujo() throws Exception {
        int idEmpresa = uno("SELECT MIN(idEmpresa) FROM empresas");
        Escenario e = new Escenario();
        e.nombre = "PRUEBA FLUJO";
        e.idEmpresa = idEmpresa;
        e.periodicidad = "MENSUAL";
        e.fechaInicio = LocalDate.of(2026, 1, 1);
        e.fechaFin = LocalDate.of(2026, 6, 30);
        e.fechaCorteReal = LocalDate.of(2026, 3, 31);
        e.saldoInicial = 1000;
        e.proyeccionGastoModo = "NINGUNO";
        ReglasFlujo.validarEscenario(e);
        e.id = FlujoEfectivoDAO.guardarEscenario(e, c);
        assertTrue(e.id > 0);
        Escenario leido = FlujoEfectivoDAO.getEscenario(e.id, c);
        assertEquals("PRUEBA FLUJO", leido.nombre);
        assertEquals(e.fechaFin, leido.fechaFin);
        assertEquals(1000, leido.saldoInicial, 1e-6);

        var r = FlujoEfectivoServicio.generar(e.id, c);
        assertEquals(6, r.flujo.size(), "un renglón por mes, sin huecos");
        double saldo = 1000;
        for (var fila : r.flujo) {
            saldo += fila.entradas() - fila.salidas();
            assertEquals(saldo, fila.saldoAcumulado, 1e-6);
        }
        if (idEmpresa > 0 && !FlujoEfectivoDAO.listarConceptos(c).isEmpty()) {
            var con = FlujoEfectivoDAO.listarConceptos(c).get(0);
            MovimientoManual m = new MovimientoManual("GASTO".equalsIgnoreCase(con.tipo), 50, LocalDate.of(2026, 1, 10),
                    Recurrencia.MENSUAL, null, con.nombre);
            m.idConcepto = con.id;
            m.idEmpresa = idEmpresa;
            ReglasFlujo.validarMovimiento(m);
            m.id = FlujoEfectivoDAO.guardarMovimientoEmpresa(m, c);
            var r2 = FlujoEfectivoServicio.generar(e.id, c);
            double signo = m.esGasto ? -1 : 1;
            assertEquals(r.flujo.get(5).saldoAcumulado + signo * 6 * 50, r2.flujo.get(5).saldoAcumulado, 1e-6,
                    "la renta mensual entra en los 6 meses");
        }
    }
}
