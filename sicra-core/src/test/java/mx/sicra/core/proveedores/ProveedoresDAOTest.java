package mx.sicra.core.proveedores;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.List;
import mx.sicra.core.datos.PoolConexiones;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * {@link ProveedoresDAO} contra un servidor real (con V240), SOLO con {@code -Dsicra.prueba.host=<host>} (base
 * LOCAL). Todo en UNA transacción que se revierte.
 */
class ProveedoresDAOTest {

    Connection real;
    ProveedoresDAO dao;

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
        dao = new ProveedoresDAO(() -> enTransaccion);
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

    int uno(String sql, Object... p) throws Exception {
        try (PreparedStatement ps = real.prepareStatement(sql)) {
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
    void listaCompletaConUsos() throws Exception {
        List<FichaProveedor> l = dao.listar();
        assertEquals(uno("SELECT COUNT(*) FROM proveedor"), l.size());
        for (FichaProveedor f : l) {
            assertEquals(uno("SELECT COUNT(*) FROM entradaalmacen WHERE idProveedor = ?", f.id()), f.entradas());
            assertEquals(f, dao.buscar(f.id()).orElseThrow());
            assertEquals(f.id(), dao.buscarPorRazonSocial(f.razonSocial().toLowerCase()).orElseThrow().id());
            assertTrue(f.entradas() + f.devoluciones() > 0 || f.ultimoMovimiento() == null);
        }
    }

    @Test
    void altaEdicionBajaYBorrado() throws Exception {
        ProveedoresServicio s = new ProveedoresServicio(dao);
        FichaProveedor n = s.crear(new DatosProveedor("zz prueba proveedor", "zzz680101a1b", "Calle 1", "9211234567",
                "", "ventas@zz.mx", "Ana", "", "", "Paga a 30 días"));
        assertEquals("ZZ PRUEBA PROVEEDOR", n.razonSocial());
        assertEquals("ZZZ680101A1B", n.datos().rfc());
        assertEquals("Paga a 30 días", n.datos().notas());
        assertTrue(n.activo());
        assertEquals(0, n.usos());
        assertNull(n.ultimoMovimiento());
        assertEquals("", n.datos().telOficina2());
        assertEquals(1, uno("SELECT COUNT(*) FROM proveedor WHERE idProveedor = ? AND TelOficina2 = '' "
                + "AND CorreoContacto = ''", n.id()));               // '' y no NULL (respaldo Swing)
        assertEquals(n.id(), dao.buscarPorRfc("zzz680101a1b").orElseThrow().id());
        FichaProveedor e = s.actualizar(n.id(), new DatosProveedor("ZZ PRUEBA PROVEEDOR", null, "", "", "", "", "",
                "", "", null));
        assertNull(e.datos().rfc());
        assertEquals("", e.datos().direccion());
        assertFalse(s.darDeBaja(n.id()).activo());
        assertFalse(s.activos().stream().anyMatch(f -> f.id() == n.id()));
        assertTrue(s.reactivar(n.id()).activo());
        s.eliminar(n.id());
        assertTrue(dao.buscar(n.id()).isEmpty());
    }
}
