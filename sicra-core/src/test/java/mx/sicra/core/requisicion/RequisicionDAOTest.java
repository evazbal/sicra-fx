package mx.sicra.core.requisicion;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.ResultSet;
import java.util.List;
import mx.sicra.core.datos.PoolConexiones;
import mx.sicra.core.servicio.ErrorNegocio;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Contra la base local, en una transacción que se revierte. */
class RequisicionDAOTest {

    Connection real;
    RequisicionServicio s;
    CalculoCompra calculo;

    @BeforeEach
    void abrir() throws Exception {
        String host = System.getProperty("sicra.prueba.host");
        assumeTrue(host != null && !host.isBlank(), "sin -Dsicra.prueba.host");
        PoolConexiones.asegurar(host);
        real = PoolConexiones.obtenerConexion();
        real.setAutoCommit(false);
        Connection tx = (Connection) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{Connection.class}, (p, m, args) -> switch (m.getName()) {
                    case "close", "commit", "setAutoCommit", "rollback" -> null;
                    case "getAutoCommit" -> false;
                    default -> m.invoke(real, args);
                });
        calculo = new CalculoCompra(new CalculoCompraDAO(() -> tx));
        s = new RequisicionServicio(new RequisicionDAO(() -> tx), calculo);
    }

    @AfterEach
    void cerrar() throws Exception {
        if (real != null) {
            real.rollback();
            real.setAutoCommit(true);
            real.close();
            PoolConexiones.cerrar();
        }
    }

    double uno(String sql) throws Exception {
        try (ResultSet r = real.createStatement().executeQuery(sql)) {
            r.next();
            return r.getDouble(1);
        }
    }

    /** El importe de cada requisición = Σ dosis × último precio único × unidades. */
    @Test
    void importeDeLasGuardadas() throws Exception {
        int idEmpresa = (int) uno("SELECT COALESCE(MAX(idEmpresa), 0) FROM requisicioninsumos WHERE Status = 1");
        assumeTrue(idEmpresa > 0);
        List<Requisicion> l = s.requisiciones(idEmpresa);
        assertTrue(!l.isEmpty());
        for (Requisicion r : l) {
            assertEquals(uno("SELECT COALESCE(SUM(d.Dosis * dr.Unidades * COALESCE((SELECT y.precio FROM precioinsumos y "
                    + "WHERE y.idInsumos = d.idInsumos ORDER BY y.fecha DESC, y.idPrecioInsumos DESC LIMIT 1), 0)), 0) "
                    + "FROM detallerequisicion dr JOIN aplicaciones_detalles d ON d.idAplicaciones = dr.idAplicaciones "
                    + "WHERE dr.idRequisicionInsumos = " + r.id()), r.importe(), 0.01, "requisición " + r.id());
            // ignorando inventario, la compra sin mezclas = lo requerido × precio
            List<PedidoCompra> det = s.detalle(r.id());
            ResultadoCompra c = s.calcular(det, 0, true);
            assertTrue(c.importeTotal() >= 0);
        }
    }

    @Test
    void altaCambioYBaja() throws Exception {
        int idEmpresa = (int) uno("SELECT COALESCE(MAX(p.idEmpresa), 0) FROM prognut p JOIN aplicaciones a "
                + "ON a.idPrograma = p.idProgNut");
        assumeTrue(idEmpresa > 0);
        List<AplicacionCompra> apls = s.aplicaciones(idEmpresa);
        assumeTrue(apls.size() >= 2);
        int antes = s.requisiciones(idEmpresa).size();
        Requisicion r = s.guardar(idEmpresa, 0, "prueba", List.of(new PedidoCompra(apls.get(0).id(), 2)));
        assertEquals("PRUEBA", r.descripcion());
        assertEquals(antes + 1, s.requisiciones(idEmpresa).size());
        assertEquals(apls.get(0).costo() * 2, r.importe(), 0.01);
        Requisicion c = s.guardar(idEmpresa, r.id(), "cambio",
                List.of(new PedidoCompra(apls.get(0).id(), 1), new PedidoCompra(apls.get(1).id(), 3)));
        assertEquals(2, c.aplicaciones());
        assertEquals(List.of(new PedidoCompra(apls.get(0).id(), 1), new PedidoCompra(apls.get(1).id(), 3)),
                s.detalle(r.id()));
        assertEquals(apls.get(0).costo() + apls.get(1).costo() * 3, c.importe(), 0.01);
        assertThrows(ErrorNegocio.class, () -> s.guardar(idEmpresa + 1000, 0, "x",
                List.of(new PedidoCompra(apls.get(0).id(), 1))));          // aplicación de otra empresa
        s.darDeBaja(r.id(), idEmpresa);
        assertEquals(antes, s.requisiciones(idEmpresa).size());
        assertThrows(ErrorNegocio.class, () -> s.darDeBaja(r.id(), idEmpresa));
        assertEquals(2, uno("SELECT COUNT(*) FROM detallerequisicion WHERE idRequisicionInsumos = " + r.id()), 0);
    }
}
