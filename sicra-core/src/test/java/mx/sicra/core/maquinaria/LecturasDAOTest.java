package mx.sicra.core.maquinaria;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.time.LocalDate;
import java.util.Map;
import mx.sicra.core.datos.PoolConexiones;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** {@link LecturasDAO} contra la base LOCAL ({@code -Dsicra.prueba.host}), en una transacción que se revierte. */
class LecturasDAOTest {

    Connection real;
    LecturasDAO dao;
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
        dao = new LecturasDAO(() -> enTransaccion);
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

    @Test
    void guardarCorregirMismoDiaYBorrar() throws Exception {
        int id = equipos.insertarEquipo(8, new DatosEquipo("PRUEBA-LECT", TipoEquipo.TRACTOR, "", "", null,
                UnidadUso.HORAS, EstatusEquipo.ACTIVO, null, null, null, ""));
        LocalDate d1 = LocalDate.of(2026, 12, 1), d2 = LocalDate.of(2026, 12, 2);
        dao.guardar(d1, Map.of(id, 100.0));
        dao.guardar(d2, Map.of(id, 110.0));
        dao.guardar(d2, Map.of(id, 112.5));   // mismo día: corrige, no duplica
        var l = dao.lecturas(id);
        assertEquals(2, l.size());
        assertEquals(112.5, l.get(1).valor(), 1e-9);
        assertTrue(dao.lecturasDeEmpresa(8).containsKey(id));
        dao.corregir(l.get(0).id(), 105);
        assertEquals(105, dao.lectura(l.get(0).id()).orElseThrow().valor(), 1e-9);
        dao.borrar(l.get(0).id());
        assertEquals(1, dao.lecturas(id).size());
        assertEquals(112.5, equipos.equipo(id).orElseThrow().ultimaLectura(), 1e-9);
    }
}
