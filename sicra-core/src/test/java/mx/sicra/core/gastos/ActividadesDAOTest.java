package mx.sicra.core.gastos;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.ResultSet;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import mx.sicra.core.datos.PoolConexiones;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** {@link ActividadesDAO} contra la base LOCAL, en una transacción que se revierte. */
class ActividadesDAOTest {

    Connection real;
    ActividadesDAO dao;

    @BeforeEach
    void abrir() throws Exception {
        String host = System.getProperty("sicra.prueba.host");
        assumeTrue(host != null && !host.isBlank(), "sin -Dsicra.prueba.host: se omite la prueba con servidor");
        PoolConexiones.asegurar(host);
        real = PoolConexiones.obtenerConexion();
        real.setAutoCommit(false);
        Connection enTransaccion = (Connection) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{Connection.class}, (p, m, args) -> switch (m.getName()) {
                    case "close", "commit", "setAutoCommit", "rollback" -> null;
                    case "getAutoCommit" -> false;
                    default -> m.invoke(real, args);
                });
        dao = new ActividadesDAO(() -> enTransaccion);
    }

    @AfterEach
    void revertir() throws Exception {
        if (real != null) {
            real.rollback();
            real.setAutoCommit(true);
            real.close();
        }
        PoolConexiones.cerrar();
    }

    /** Lista en bloque = lectura una por una (mismos renglones) y la marca de reparto = filas en la base. */
    @Test
    void listaEnBloqueIgualALecturaIndividual() throws Exception {
        int empresa;
        try (ResultSet rs = real.createStatement().executeQuery(
                "SELECT idempresa FROM actividades_distribuibles GROUP BY idempresa ORDER BY COUNT(*) DESC LIMIT 1")) {
            assumeTrue(rs.next(), "sin gastos distribuibles en la base");
            empresa = rs.getInt(1);
        }
        List<ActividadDistribuible> todas = dao.actividades(empresa, null, null);
        Map<Integer, Boolean> conReparto = new HashMap<>();
        try (ResultSet rs = real.createStatement().executeQuery("SELECT ad.idActividadesDistribuibles, "
                + "COUNT(g.idActividadesDistribuibles) FROM actividades_distribuibles ad "
                + "LEFT JOIN gasto_distribuido_lote_detalle g ON g.idActividadesDistribuibles = ad.idActividadesDistribuibles "
                + "WHERE ad.idempresa = " + empresa + " GROUP BY ad.idActividadesDistribuibles")) {
            while (rs.next()) {
                conReparto.put(rs.getInt(1), rs.getInt(2) > 0);
            }
        }
        assertEquals(conReparto.size(), todas.size());
        for (ActividadDistribuible a : todas) {
            assertEquals(GastosDAO.leer(real, a.id()), a.gasto(), "gasto " + a.id());
            assertEquals(conReparto.get(a.id()), a.repartido(), "reparto " + a.id());
        }
        for (int i = 1; i < todas.size(); i++) {
            assertFalse(todas.get(i).fecha().isAfter(todas.get(i - 1).fecha()));
        }
        LocalDate desde = todas.get(todas.size() / 2).fecha();
        assertTrue(dao.actividades(empresa, desde, null).stream().allMatch(a -> !a.fecha().isBefore(desde)));
    }

    @Test
    void altaCambioYBajaEnUnaTransaccion() throws Exception {
        int empresa, concepto, lote;
        try (ResultSet rs = real.createStatement().executeQuery("SELECT ad.idempresa, ad.idActividades, g.idLote "
                + "FROM actividades_distribuibles ad JOIN gasto_distribuido_lote_detalle g "
                + "ON g.idActividadesDistribuibles = ad.idActividadesDistribuibles WHERE ad.Origen = 'D' LIMIT 1")) {
            assumeTrue(rs.next(), "sin gastos repartidos en la base");
            empresa = rs.getInt(1);
            concepto = rs.getInt(2);
            lote = rs.getInt(3);
        }
        assertTrue(dao.concepto(concepto).orElseThrow().distribuible());
        LocalDate d = LocalDate.of(2026, 12, 1);
        GastoActividad g = new GastoActividad(List.of(), List.of(), List.of(
                new RenglonServicio(0, servicio(), "PRUEBA", "F-1", 2, 50, d, d)));
        FilaReparto f = new FilaReparto(d, lote, TipoGasto.SERVICIO, g.servicios().get(0).idServicio(), 2, 50, 100, 1);
        int id = dao.crear(empresa, new CabeceraGasto(d, concepto), g, List.of(f));
        ActividadDistribuible a = dao.actividad(id).orElseThrow();
        assertEquals('D', a.origen());
        assertTrue(a.boleta() > 0);
        assertEquals(100, a.total(), 1e-9);
        assertTrue(a.repartido());
        dao.actualizar(id, new CabeceraGasto(d.minusDays(1), concepto), g, List.of());
        a = dao.actividad(id).orElseThrow();
        assertEquals(d.minusDays(1), a.fecha());
        assertTrue(a.sinRepartir());
        dao.eliminar(id);
        assertTrue(dao.actividad(id).isEmpty());
    }

    private int servicio() throws Exception {
        try (ResultSet rs = real.createStatement().executeQuery("SELECT idInsumos FROM servicios_distribuibles LIMIT 1")) {
            assumeTrue(rs.next(), "sin servicios");
            return rs.getInt(1);
        }
    }
}
