package mx.sicra.core.personal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.List;
import mx.sicra.core.datos.PoolConexiones;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** {@link PersonalDAO} contra un servidor real, SOLO con {@code -Dsicra.prueba.host=<host>}. Solo lectura. */
class PersonalDAOTest {

    Connection c;
    PersonalDAO dao;

    @BeforeEach
    void abrir() throws Exception {
        String host = System.getProperty("sicra.prueba.host");
        assumeTrue(host != null && !host.isBlank(), "sin -Dsicra.prueba.host: se omite la prueba con servidor");
        PoolConexiones.asegurar(host);
        c = PoolConexiones.obtenerConexion();
        dao = new PersonalDAO(() -> PoolConexiones.obtenerConexion());
    }

    @AfterEach
    void cerrar() throws Exception {
        if (c != null) {
            c.close();
        }
        PoolConexiones.cerrar();
    }

    int contar(String sql) throws Exception {
        try (PreparedStatement ps = c.prepareStatement(sql); ResultSet rs = ps.executeQuery()) {
            rs.next();
            return rs.getInt(1);
        }
    }

    @Test
    void activosYGrupos() throws Exception {
        List<Empleado> l = dao.activos();
        assertEquals(contar("SELECT COUNT(*) FROM personal WHERE StatusActivo = 1"), l.size());
        List<GrupoTrabajo> g = dao.gruposConPersonal();
        for (Empleado e : l) {
            if (!e.grupo().isEmpty()) {
                assertTrue(g.contains(new GrupoTrabajo(e.idGrupo(), e.grupo())), e.toString());
            }
        }
        assertEquals(g.size(), g.stream().distinct().count());
    }

    @Test
    void salariosConSuUltimoPrecioYSinBajas() throws Exception {
        List<Salario> l = dao.salarios();
        assertEquals(contar("SELECT COUNT(*) FROM insumos i WHERE i.Categoria = 'MANO DE OBRA' "
                + "AND COALESCE(i.Status, 1) <> 0 AND EXISTS (SELECT 1 FROM precioinsumos x WHERE x.idInsumos = i.idInsumos)"),
                l.size());
        for (Salario s : l) {
            try (PreparedStatement ps = c.prepareStatement("SELECT MAX(fecha) = (SELECT fecha FROM precioinsumos "
                    + "WHERE idPrecioInsumos = ?) FROM precioinsumos WHERE idInsumos = ?")) {
                ps.setInt(1, s.idPrecio());
                ps.setInt(2, s.idInsumo());
                try (ResultSet rs = ps.executeQuery()) {
                    rs.next();
                    assertTrue(rs.getBoolean(1), "no es el último precio: " + s);
                }
            }
        }
        assertFalse(l.isEmpty());
    }
}
