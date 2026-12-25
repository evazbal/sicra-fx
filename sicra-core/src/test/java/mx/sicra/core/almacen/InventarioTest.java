package mx.sicra.core.almacen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import mx.sicra.core.datos.PoolConexiones;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Contra el servidor de prueba. Los movimientos corren dentro de una transacción que se DESHACE al final (solo sobre
 * pares que ya existen: no crea renglones). El invariante solo lee.
 */
class InventarioTest {

    private static final double D = 1e-6;

    @BeforeEach
    void abrir() {
        String host = System.getProperty("sicra.prueba.host");
        assumeTrue(host != null && !host.isBlank(), "sin -Dsicra.prueba.host: se omite la prueba con servidor");
        PoolConexiones.asegurar(host);
    }

    @Test
    void elInventarioCuadraConLosMovimientosYConLaGlobal() throws Exception {
        try (Connection c = PoolConexiones.obtenerConexion()) {
            assertEquals(0, uno(c, "SELECT COUNT(*) FROM inventario_almacen ia LEFT JOIN (SELECT idAlmacen, idInsumos, "
                    + "SUM(signo*Cantidad) s FROM vw_movimientos_almacen WHERE estado=1 GROUP BY idAlmacen, idInsumos) v "
                    + "ON v.idAlmacen=ia.idAlmacen AND v.idInsumos=ia.idInsumos "
                    + "WHERE ABS(ia.Existencia - COALESCE(v.s,0)) > 0.001"), D, "pares que no cuadran con la vista");
            assertEquals(0, uno(c, "SELECT COUNT(*) FROM insumos i LEFT JOIN (SELECT idInsumos, SUM(Existencia) s "
                    + "FROM inventario_almacen GROUP BY idInsumos) t ON t.idInsumos=i.idInsumos "
                    + "WHERE ABS(COALESCE(i.Existencia,0) - COALESCE(t.s,0)) > 0.001"), D,
                    "insumos cuya existencia global no es la suma de sus almacenes");
        }
    }

    @Test
    void entrarSacarAjustarYTrasladarSinDejarRastro() throws Exception {
        try (Connection c = PoolConexiones.obtenerConexion()) {
            int[] par = par(c);
            assumeTrue(par != null, "sin un insumo con existencia");
            int alm = par[0], otro = par[1], ins = par[2];
            double a0 = Inventario.existencia(c, alm, ins), o0 = otro > 0 ? Inventario.existencia(c, otro, ins) : 0, g0 = global(c, ins);
            c.setAutoCommit(false);
            try {
                Inventario.entrar(c, alm, ins, 2.5);
                assertEquals(a0 + 2.5, Inventario.existencia(c, alm, ins), D);
                assertEquals(g0 + 2.5, global(c, ins), D);
                Inventario.sacar(c, alm, ins, 1);
                assertEquals(a0 + 1.5, Inventario.existencia(c, alm, ins), D);
                assertEquals(g0 + 1.5, global(c, ins), D);

                // el gate: pedir más de lo que hay no cambia nada (ni el almacén ni la global)
                SQLException ex = assertThrows(SQLException.class, () -> Inventario.sacar(c, alm, ins, a0 + 100));
                assertTrue(ex.getMessage().contains("insuficiente"));
                assertEquals(a0 + 1.5, Inventario.existencia(c, alm, ins), D);
                assertEquals(g0 + 1.5, global(c, ins), D);
                List<Inventario.Faltante> f = Inventario.faltantes(c, alm, Map.of(ins, a0 + 100));
                assertEquals(1, f.size());
                assertEquals(a0 + 1.5, f.get(0).disponible(), D);
                assertTrue(Inventario.faltantes(c, alm, Map.of(ins, 1.0)).isEmpty());

                Inventario.ajustar(c, alm, ins, -1.5);
                assertEquals(a0, Inventario.existencia(c, alm, ins), D);
                assertEquals(g0, global(c, ins), D);

                // traspaso: reubica, la global no cambia (solo si el insumo ya tiene renglón en otro almacén)
                if (otro > 0) {
                Inventario.trasladar(c, alm, otro, ins, a0);
                assertEquals(0, Inventario.existencia(c, alm, ins), D);
                assertEquals(o0 + a0, Inventario.existencia(c, otro, ins), D);
                assertEquals(g0, global(c, ins), D);
                assertThrows(SQLException.class, () -> Inventario.trasladar(c, alm, otro, ins, 1));
                }
            } finally {
                c.rollback();
                c.setAutoCommit(true);
            }
            assertEquals(a0, Inventario.existencia(c, alm, ins), D);
            if (otro > 0) {
                assertEquals(o0, Inventario.existencia(c, otro, ins), D);
            }
            assertEquals(g0, global(c, ins), D);
        }
    }

    /**
     * Un insumo con existencia &gt; 1 en un almacén: {almacén, otro almacén donde ya tiene renglón (0 = ninguno),
     * insumo}; prefiere los que están en dos almacenes.
     */
    private static int[] par(Connection c) throws SQLException {
        try (PreparedStatement p = c.prepareStatement("SELECT a.idAlmacen, COALESCE(MIN(b.idAlmacen),0) o, a.idInsumos "
                + "FROM inventario_almacen a LEFT JOIN inventario_almacen b ON b.idInsumos=a.idInsumos AND b.idAlmacen<>a.idAlmacen "
                + "WHERE a.Existencia > 1 GROUP BY a.idAlmacen, a.idInsumos ORDER BY o DESC, a.idInsumos LIMIT 1");
                ResultSet rs = p.executeQuery()) {
            return rs.next() ? new int[]{rs.getInt(1), rs.getInt(2), rs.getInt(3)} : null;
        }
    }

    private static double global(Connection c, int ins) throws SQLException {
        return uno(c, "SELECT Existencia FROM insumos WHERE idInsumos=" + ins);
    }

    private static double uno(Connection c, String sql) throws SQLException {
        try (PreparedStatement p = c.prepareStatement(sql); ResultSet rs = p.executeQuery()) {
            rs.next();
            return rs.getDouble(1);
        }
    }
}
