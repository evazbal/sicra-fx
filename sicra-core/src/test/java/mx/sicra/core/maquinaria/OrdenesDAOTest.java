package mx.sicra.core.maquinaria;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.ResultSet;
import java.time.LocalDate;
import java.util.List;
import mx.sicra.core.datos.PoolConexiones;
import mx.sicra.core.gastos.FilaReparto;
import mx.sicra.core.gastos.GastoActividad;
import mx.sicra.core.gastos.GastosDAO;
import mx.sicra.core.gastos.RenglonInsumo;
import mx.sicra.core.gastos.RenglonServicio;
import mx.sicra.core.gastos.TipoGasto;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** {@link OrdenesDAO} y {@link GastosDAO} contra la base LOCAL, en una transacción que se revierte. */
class OrdenesDAOTest {

    Connection real;
    OrdenesDAO dao;
    GastosDAO gastos;
    MaquinariaDAO equipos;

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
        dao = new OrdenesDAO(() -> enTransaccion);
        gastos = new GastosDAO(() -> enTransaccion);
        equipos = new MaquinariaDAO(() -> enTransaccion);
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

    private int primero(String sql) throws Exception {
        try (ResultSet rs = real.createStatement().executeQuery(sql)) {
            assumeTrue(rs.next(), "faltan datos de catálogo para la prueba");
            return rs.getInt(1);
        }
    }

    @Test
    void ordenConSuCostoYSuReparto() throws Exception {
        int actividad = primero("SELECT idActividades FROM actividades ORDER BY idActividades LIMIT 1");
        int insumo = primero("SELECT idInsumos FROM insumos ORDER BY idInsumos LIMIT 1");
        int eq = equipos.insertarEquipo(8, new DatosEquipo("PRUEBA-ORDEN", TipoEquipo.TRACTOR, "X", "Y", null,
                UnidadUso.HORAS, EstatusEquipo.ACTIVO, null, null, null, ""));
        int s1 = equipos.insertarServicio(new DatosServicio("PRUEBA orden 1", "", AplicaA.TODOS));
        int s2 = equipos.insertarServicio(new DatosServicio("PRUEBA orden 2", "", AplicaA.TODOS));
        LocalDate f = LocalDate.of(2026, 12, 1);
        GastoActividad g = new GastoActividad(List.of(), List.of(new RenglonInsumo(0, insumo, "", "FAC-1", 10, 25)),
                List.of(new RenglonServicio(0, insumo, "", "", 1, 500, f, f)));
        List<FilaReparto> filas = List.of(new FilaReparto(f, primero("SELECT idLote FROM lotes LIMIT 1"),
                TipoGasto.INSUMO, insumo, 10, 25, 250, 1));
        int id = dao.crear(8, actividad, eq, new DatosOrden(f, 120.0, TipoMtto.PREVENTIVO, "obs", List.of(s1, s2)), g,
                filas);
        OrdenServicio o = dao.orden(id).orElseThrow();
        assertTrue(o.boleta() > 0);
        assertEquals(2, o.servicios());
        assertEquals(750, o.total(), 1e-9);
        assertEquals(120.0, o.lectura(), 1e-9);
        assertEquals(1, dao.ordenes(eq).size());

        // quitar un servicio, cambiar fecha y tipo; el insumo se actualiza y el servicio se quita
        GastoActividad leido = gastos.gasto(id);
        assertEquals("FAC-1", leido.insumos().get(0).documento());
        var ins = leido.insumos().get(0);
        GastoActividad g2 = new GastoActividad(List.of(), List.of(new RenglonInsumo(ins.id(), insumo, "", "FAC-2", 4,
                25)), List.of());
        dao.actualizar(id, eq, new DatosOrden(f.plusDays(1), 121.0, TipoMtto.CORRECTIVO, "", List.of(s2)), g2,
                List.of());
        o = dao.orden(id).orElseThrow();
        assertEquals(1, o.servicios());
        assertEquals(TipoMtto.CORRECTIVO, o.tipo());
        assertEquals(100, o.total(), 1e-9);
        assertEquals(ins.id(), gastos.gasto(id).insumos().get(0).id());
        assertEquals(s2, dao.lineas(id).get(0).idServicio());
        assertTrue(gastos.lotes(8).stream().allMatch(l -> l.superficie() > 0));

        dao.eliminar(id);
        assertTrue(dao.orden(id).isEmpty());
        assertTrue(gastos.gasto(id).vacio());
    }
}
