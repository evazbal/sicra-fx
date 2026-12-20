package mx.sicra.core.insumos;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import mx.sicra.core.datos.PoolConexiones;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** {@link InsumosSeleccionDAO} contra un servidor real, SOLO con {@code -Dsicra.prueba.host=<host>}. Solo lectura. */
class InsumosSeleccionDAOTest {

    Connection c;
    InsumosSeleccionDAO dao;

    @BeforeEach
    void abrir() throws Exception {
        String host = System.getProperty("sicra.prueba.host");
        assumeTrue(host != null && !host.isBlank(), "sin -Dsicra.prueba.host: se omite la prueba con servidor");
        PoolConexiones.asegurar(host);
        c = PoolConexiones.obtenerConexion();
        dao = new InsumosSeleccionDAO(() -> PoolConexiones.obtenerConexion());
    }

    @AfterEach
    void cerrar() throws Exception {
        if (c != null) {
            c.close();
        }
        PoolConexiones.cerrar();
    }

    int uno(String sql, Object... p) throws Exception {
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            for (int i = 0; i < p.length; i++) {
                ps.setObject(i + 1, p[i]);
            }
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    @Test
    void todosLosActivosYPorCategoria() throws Exception {
        List<InsumoElegible> todos = dao.listar(new ConsultaInsumos(List.of(), 0, 0, false));
        assertEquals(uno("SELECT COUNT(*) FROM insumos WHERE Status = 1"), todos.size());
        List<InsumoElegible> dos = dao.listar(new ConsultaInsumos(List.of("COMBUSTIBLES", "SERVICIOS"), 0, 0, false));
        assertEquals(uno("SELECT COUNT(*) FROM insumos WHERE Status = 1 AND Categoria IN ('COMBUSTIBLES','SERVICIOS')"), dos.size());
        assertTrue(dos.stream().allMatch(i -> i.categoria().equals("COMBUSTIBLES") || i.categoria().equals("SERVICIOS")));
        assertEquals(uno("SELECT COUNT(*) FROM insumos WHERE Status = 1 AND NOT EXISTS (SELECT 1 FROM precioinsumos p "
                + "WHERE p.idInsumos = insumos.idInsumos)"), (int) todos.stream().filter(i -> !i.tienePrecio()).count());
    }

    @Test
    void ultimoPrecio() throws Exception {
        for (InsumoElegible i : dao.listar(new ConsultaInsumos(List.of(), 0, 0, false))) {
            if (i.tienePrecio()) {
                assertEquals(1, uno("SELECT MAX(fecha) = (SELECT fecha FROM precioinsumos WHERE idPrecioInsumos = ?) "
                        + "FROM precioinsumos WHERE idInsumos = ?", i.idPrecio(), i.id()), i.toString());
            }
        }
    }

    @Test
    void existenciaPorAlmacenYGlobal() throws Exception {
        int idEmpresa = uno("SELECT COALESCE(MIN(idEmpresa), 0) FROM almacenes WHERE Activo = 1");
        assumeTrue(idEmpresa > 0, "sin almacenes activos");
        List<Almacen> almacenes = dao.almacenes(idEmpresa);
        assertTrue(!almacenes.isEmpty());
        Almacen a = almacenes.get(0);
        ConsultaInsumos q = new ConsultaInsumos(List.of(), idEmpresa, a.id(), true);
        List<InsumoElegible> conExistencia = dao.listar(q);
        assertEquals(uno("SELECT COUNT(*) FROM inventario_almacen ia JOIN insumos i ON i.idInsumos = ia.idInsumos "
                + "WHERE ia.idAlmacen = ? AND ia.Existencia > 0 AND i.Status = 1", a.id()), conExistencia.size());
        Map<Integer, Double> global = dao.listar(q.conAlmacen(0)).stream()
                .collect(Collectors.toMap(InsumoElegible::id, InsumoElegible::existencia));
        for (InsumoElegible i : conExistencia) {
            assertTrue(global.get(i.id()) >= i.existencia() - 1e-9, i.toString());   // global = suma de almacenes
        }
    }
}
