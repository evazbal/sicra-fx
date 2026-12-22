package mx.sicra.core.maquinaria;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.time.LocalDate;
import mx.sicra.core.datos.PoolConexiones;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * {@link MaquinariaDAO} contra un servidor real, SOLO con {@code -Dsicra.prueba.host=<host>} (base LOCAL). Todo en
 * UNA transacción que se revierte.
 */
class MaquinariaDAOTest {

    Connection real;
    MaquinariaDAO dao;

    @BeforeEach
    void abrir() throws Exception {
        String host = System.getProperty("sicra.prueba.host");
        assumeTrue(host != null && !host.isBlank(), "sin -Dsicra.prueba.host: se omite la prueba con servidor");
        PoolConexiones.asegurar(host);
        real = PoolConexiones.obtenerConexion();
        real.setAutoCommit(false);
        Connection enTransaccion = (Connection) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{Connection.class}, (p, m, args) -> switch (m.getName()) {
                    case "close", "commit", "setAutoCommit" -> null;
                    case "getAutoCommit" -> false;
                    default -> m.invoke(real, args);
                });
        dao = new MaquinariaDAO(() -> enTransaccion);
    }

    @AfterEach
    void revertir() throws Exception {
        if (real != null) {
            if (!real.getAutoCommit()) {
                real.rollback();
                real.setAutoCommit(true);
            }
            real.close();
        }
        PoolConexiones.cerrar();
    }

    @Test
    void equipoConUsosYUltimaLectura() throws Exception {
        int id = dao.insertarEquipo(8, new DatosEquipo("PRUEBA-DAO", TipoEquipo.CAMION, "FORD", "F350", 2020,
                UnidadUso.KM, EstatusEquipo.ACTIVO, LocalDate.of(2021, 1, 5), 450000.5, null, "x"));
        Equipo e = dao.equipo(id).orElseThrow();
        assertEquals(0, e.usos());
        assertNull(e.ultimaLectura());
        assertNull(e.datos().vidaUtilAnios());
        assertEquals(450000.5, e.datos().valorAdquisicion(), 1e-9);
        for (String[] l : new String[][]{{"2026-01-10", "1000"}, {"2026-03-10", "2500"}}) {
            try (PreparedStatement ps = real.prepareStatement(
                    "INSERT INTO maquinaria_lectura (idMaquinaria, Fecha, LecturaAcumulada) VALUES (?,?,?)")) {
                ps.setInt(1, id);
                ps.setString(2, l[0]);
                ps.setDouble(3, Double.parseDouble(l[1]));
                ps.executeUpdate();
            }
        }
        e = dao.equipo(id).orElseThrow();
        assertEquals(2, e.lecturas());
        assertTrue(e.unidadFija());
        assertEquals(2500, e.ultimaLectura(), 1e-9);
        assertEquals(LocalDate.of(2026, 3, 10), e.fechaUltimaLectura());
        assertTrue(dao.equipoPorNoEconomico(8, " prueba-dao ").isPresent());
        dao.cambiarEstatus(id, EstatusEquipo.BAJA);
        assertTrue(dao.equipo(id).orElseThrow().deBaja());
        assertTrue(dao.equipos(8).stream().anyMatch(x -> x.id() == id));
    }

    @Test
    void servicioAltaCambioYBorrado() throws Exception {
        int id = dao.insertarServicio(new DatosServicio("PRUEBA DAO servicio", "d", AplicaA.IMPLEMENTO));
        ServicioMtto s = dao.servicio(id).orElseThrow();
        assertTrue(s.activo());
        assertEquals(0, s.usos());
        dao.actualizarServicio(id, new DatosServicio("PRUEBA DAO servicio 2", "", AplicaA.TODOS));
        dao.cambiarActivoServicio(id, false);
        s = dao.servicioPorNombre("prueba dao servicio 2").orElseThrow();
        assertFalse(s.activo());
        assertEquals(AplicaA.TODOS, s.datos().aplicaA());
        dao.borrarServicio(id);
        assertTrue(dao.servicio(id).isEmpty());
        assertTrue(dao.servicios().size() >= 25);
    }
}
