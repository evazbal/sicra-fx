package mx.sicra.core.programas;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import mx.sicra.core.datos.PoolConexiones;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Escritura de {@link ProgramasDAO} contra un servidor real, SOLO con {@code -Dsicra.prueba.host=<host>} (base
 * LOCAL). Todo en UNA transacción que se revierte.
 */
class ProgramasEscrituraDAOTest {

    Connection real;
    ProgramasDAO dao;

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
        dao = new ProgramasDAO(() -> enTransaccion);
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

    /** El programa con más aplicaciones (y sus insumos) de la base. */
    int programaConAplicaciones() throws Exception {
        return uno("SELECT idPrograma FROM aplicaciones GROUP BY idPrograma ORDER BY COUNT(*) DESC LIMIT 1");
    }

    @Test
    void crearActualizarConZonaYEliminar() throws Exception {
        int zona = uno("SELECT MIN(idBalanceNutrientes) FROM balancenutrientes WHERE idCultivo = 1");
        int otraZona = uno("SELECT MAX(idBalanceNutrientes) FROM balancenutrientes");
        int id = dao.crear(8, new DatosPrograma("PRUEBA F2", 1, zona, "MD2", "2025-2027", "", 60000));
        assertEquals(1, uno("SELECT COUNT(*) FROM prognut WHERE idProgNut = ? AND NombrePrograma = 'PRUEBA F2' "
                + "AND Densidad = 60000 AND idCultivo = 1 AND Ciclo = '2025-2027'", id));
        assertEquals(0, dao.actualizar(id, new DatosPrograma("PRUEBA F2B", 1, otraZona, "", "2026-2027", "X", 1), true,
                true));
        assertEquals(otraZona, uno("SELECT idBalanceNutrientes FROM prognut WHERE idProgNut = ?", id));
        UsosPrograma u = dao.usos(id);
        assertFalse(u.enUso());
        dao.eliminar(id);
        assertEquals(0, uno("SELECT COUNT(*) FROM prognut WHERE idProgNut = ?", id));
    }

    @Test
    void cambiarZonaYDensidadLasPoneEnTodasSusAplicaciones() throws Exception {
        int p = programaConAplicaciones();
        int otraZona = uno("SELECT MAX(idBalanceNutrientes) FROM balancenutrientes");
        ProgramaListado antes = dao.programas(
                uno("SELECT idEmpresa FROM prognut WHERE idProgNut = ?", p)).stream()
                .filter(x -> x.id() == p).findFirst().orElseThrow();
        int n = dao.actualizar(p, new DatosPrograma(antes.nombre(), antes.idCultivo(), otraZona, antes.variedad(),
                antes.ciclo(), antes.destino(), 12345), true, true);
        assertEquals(uno("SELECT COUNT(*) FROM aplicaciones WHERE idPrograma = ?", p), n);
        assertEquals(0, uno("SELECT COUNT(*) FROM aplicaciones WHERE idPrograma = ? AND (idBalanceNutrientes <> ? "
                + "OR Densidad IS NULL OR Densidad <> 12345)", p, otraZona));
        assertEquals(12345, uno("SELECT Densidad FROM prognut WHERE idProgNut = ?", p));
    }

    @Test
    void clonarCopiaAplicacionesEInsumosIdenticos() throws Exception {
        int p = programaConAplicaciones();
        int clon = dao.clonar(p);
        assertEquals(1, uno("SELECT COUNT(*) FROM prognut a JOIN prognut b ON b.idProgNut = ? WHERE a.idProgNut = ? "
                + "AND b.NombrePrograma = LEFT(CONCAT('Clon_', a.NombrePrograma), 80) "
                + "AND b.idCultivo <=> a.idCultivo AND b.idBalanceNutrientes <=> a.idBalanceNutrientes "
                + "AND b.Densidad <=> a.Densidad AND b.Ciclo <=> a.Ciclo", clon, p));
        assertEquals(uno("SELECT COUNT(*) FROM aplicaciones WHERE idPrograma = ?", p),
                uno("SELECT COUNT(*) FROM aplicaciones WHERE idPrograma = ?", clon));
        // Mismas aplicaciones (fecha, descripción, agua, objetivo, etapa) con los mismos insumos y dosis exactas.
        String firma = "SELECT COUNT(*) FROM (SELECT a.Fecha, a.Descripcion, a.VolAgua, a.objetivo_nutrimental, "
                + "a.etapa_objetivo, d.idInsumos, d.Dosis FROM aplicaciones a JOIN aplicaciones_detalles d "
                + "ON d.idAplicaciones = a.idAplicaciones WHERE a.idPrograma = ?) x";
        int renglones = uno(firma, p);
        assertTrue(renglones > 0);
        assertEquals(renglones, uno(firma, clon));
        assertEquals(renglones, uno("SELECT COUNT(*) FROM (SELECT a.Fecha, a.Descripcion, a.VolAgua, "
                + "a.objetivo_nutrimental, a.etapa_objetivo, d.idInsumos, d.Dosis FROM aplicaciones a JOIN "
                + "aplicaciones_detalles d ON d.idAplicaciones = a.idAplicaciones WHERE a.idPrograma = ? "
                + "INTERSECT ALL SELECT a.Fecha, a.Descripcion, a.VolAgua, a.objetivo_nutrimental, a.etapa_objetivo, "
                + "d.idInsumos, d.Dosis FROM aplicaciones a JOIN aplicaciones_detalles d ON d.idAplicaciones = "
                + "a.idAplicaciones WHERE a.idPrograma = ?) x", p, clon));
        dao.eliminar(clon);
        assertEquals(0, uno("SELECT COUNT(*) FROM aplicaciones WHERE idPrograma = ?", clon));
    }

    @Test
    void usosCuentaLotesYActividades() throws Exception {
        int p = uno("SELECT idProgNut FROM lotes WHERE idProgNut IS NOT NULL LIMIT 1");
        UsosPrograma u = dao.usos(p);
        assertEquals(uno("SELECT COUNT(*) FROM lotes WHERE idProgNut = ?", p), u.lotes());
        assertTrue(u.enUso());
    }
}
