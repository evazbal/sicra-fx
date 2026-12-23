package mx.sicra.core.ia.verificacion;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.time.LocalDate;
import java.util.List;
import mx.sicra.core.datos.PoolConexiones;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Contra la BD local, dentro de una transacción que se deshace al final. */
class VerificacionesDAOTest {

    Connection real;
    VerificacionesDAO dao;

    @BeforeEach
    void abrir() throws Exception {
        String host = System.getProperty("sicra.prueba.host");
        assumeTrue(host != null && !host.isBlank(), "sin -Dsicra.prueba.host: se omite la prueba con servidor");
        PoolConexiones.asegurar(host);
        real = PoolConexiones.obtenerConexion();
        real.setAutoCommit(false);
        Connection enTransaccion = (Connection) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{Connection.class}, (p, m, a) -> switch (m.getName()) {
                    case "close", "commit", "setAutoCommit", "rollback" -> null;
                    default -> m.invoke(real, a);
                });
        dao = new VerificacionesDAO(() -> enTransaccion);
    }

    @AfterEach
    void cerrar() throws Exception {
        if (real != null) {
            real.rollback();
            real.setAutoCommit(true);
            real.close();
        }
        PoolConexiones.cerrar();
    }

    private int insertar(String caso, int idInterp, int marcas, String fecha) throws Exception {
        try (PreparedStatement ps = real.prepareStatement("INSERT INTO ia_verificacion (tipo_caso, id_referencia, "
                + "id_interpretacion, anotacion, backend, modelo, motivo, preguntas, respuestas, marcas, detalle, fecha) "
                + "VALUES (?, ?, ?, 'VERIFICADO_INDEPENDIENTE', 'TYPESAFE', 'm', '', 2, 2, ?, ?, ?)",
                java.sql.Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, caso);
            ps.setInt(2, 987654);
            ps.setInt(3, idInterp);
            ps.setInt(4, marcas);
            ps.setString(5, marcas > 0 ? "{\"parrafo_1\":{\"tipo\":\"verdad\",\"probabilidad\":0.8,\"marcada\":true}}" : "{}");
            ps.setString(6, fecha);
            ps.executeUpdate();
            try (var k = ps.getGeneratedKeys()) {
                k.next();
                return k.getInt(1);
            }
        }
    }

    @Test
    void filtraYLeeLaBitacora() throws Exception {
        int a = insertar("APLICACION", 987001, 1, "2031-01-10 08:00:00");
        int b = insertar("APLICACION", 987002, 0, "2031-01-12 08:00:00");
        insertar("SUELO", 987003, 0, "2031-01-11 08:00:00");
        FiltroVerificaciones f = new FiltroVerificaciones();
        f.tipoCaso = "APLICACION";
        f.fechaDesde = LocalDate.of(2031, 1, 10);
        f.fechaHasta = LocalDate.of(2031, 1, 12);   // inclusive: entra la del día 12
        List<VerificacionGuardada> l = dao.listar(f);
        assertEquals(List.of(b, a), l.stream().map(r -> r.id).toList());
        f.soloConObservaciones = true;
        List<VerificacionGuardada> obs = dao.listar(f);
        assertEquals(1, obs.size());
        assertEquals(List.of("Párrafo 1 — probabilidad 0.8"), dao.marcadasPorId(obs).get(a));
        VerificacionGuardada completa = dao.obtener(a);
        assertEquals(987001, completa.idInterpretacion);
        assertEquals(a, dao.ultimaDeInterpretacion("APLICACION", 987001).id);
        assertEquals(b, dao.ultima("APLICACION", 987654).id);
        assertNull(dao.obtener(-1));
        assertTrue(dao.ultimaGlobal() != null);
    }
}
