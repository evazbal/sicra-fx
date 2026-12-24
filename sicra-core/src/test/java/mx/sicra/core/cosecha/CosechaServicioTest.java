package mx.sicra.core.cosecha;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Savepoint;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import mx.sicra.core.cosecha.CosechaServicio.Guardado;
import mx.sicra.core.datos.PoolConexiones;
import mx.sicra.core.servicio.ErrorNegocio;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * {@link CosechaServicio} contra la base LOCAL, todo dentro de una transacción que se revierte (las transacciones del
 * DAO se simulan con puntos de guardado).
 */
class CosechaServicioTest {

    Connection real;
    CosechaDAO dao;
    CosechaServicio servicio;
    int idEmpresa;
    int idMelga;
    int idMelga2;

    @BeforeEach
    void abrir() throws Exception {
        String host = System.getProperty("sicra.prueba.host");
        assumeTrue(host != null && !host.isBlank(), "sin -Dsicra.prueba.host: se omite la prueba con servidor");
        PoolConexiones.asegurar(host);
        real = PoolConexiones.obtenerConexion();
        real.setAutoCommit(false);
        List<Savepoint> puntos = new ArrayList<>();
        Connection simulada = (Connection) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{Connection.class}, (p, m, args) -> {
                    switch (m.getName()) {
                        case "close":
                            return null;
                        case "getAutoCommit":
                            return puntos.isEmpty();
                        case "setAutoCommit":
                            if (!(Boolean) args[0]) {
                                puntos.add(real.setSavepoint());
                            } else if (!puntos.isEmpty()) {
                                puntos.remove(puntos.size() - 1);
                            }
                            return null;
                        case "commit":
                            return null;
                        case "rollback":
                            if (!puntos.isEmpty()) {
                                real.rollback(puntos.get(puntos.size() - 1));
                            }
                            return null;
                        default:
                            try {
                                return m.invoke(real, args);
                            } catch (InvocationTargetException e) {
                                throw e.getCause();
                            }
                    }
                });
        dao = new CosechaDAO(() -> simulada, null);
        servicio = new CosechaServicio(dao);
        try (ResultSet rs = real.createStatement().executeQuery("SELECT e.idEmpresa, m.idMelga FROM melgas m "
                + "JOIN lotes l ON l.idLote = m.idLote JOIN predios p ON p.idPredio = l.idPredio "
                + "JOIN embarques e ON e.idEmpresa = p.idEmpresa WHERE m.cosechada = 0 GROUP BY e.idEmpresa, "
                + "m.idMelga ORDER BY m.idMelga LIMIT 2")) {
            assumeTrue(rs.next(), "sin melgas sin cosechar");
            idEmpresa = rs.getInt(1);
            idMelga = rs.getInt(2);
            idMelga2 = rs.next() ? rs.getInt(2) : idMelga;
        }
    }

    @AfterEach
    void revertir() throws Exception {
        if (real != null) {
            real.rollback();
            real.setAutoCommit(true);
            real.close();
        }
    }

    int cuenta(String sql) throws Exception {
        try (ResultSet rs = real.createStatement().executeQuery(sql)) {
            rs.next();
            return rs.getInt(1);
        }
    }

    Bloque bloque(int melga, double estibas, boolean ultimo) {
        return new Bloque(0, melga, "", 0, "", 0, "", 0, "GRANDE", estibas, 6, 25, ultimo);
    }

    CapturaEmbarque nueva(Bloque... b) {
        return new CapturaEmbarque(new Embarque(0, LocalDate.of(2026, 12, 20), 12_345.5, 3.25, Destino.NACIONAL,
                Transporte.TORTON, "ZZ PRUEBA COSECHA", "CHOFER", "ABC-123", "OBS"), List.of(b));
    }

    @Test
    void altaReleerYSinCambios() throws Exception {
        int antes = cuenta("SELECT COUNT(*) FROM embarques");
        Guardado g = servicio.guardar(idEmpresa, null, nueva(bloque(idMelga, 10, false), bloque(idMelga2, 4, false)));
        CapturaEmbarque c = assertInstanceOf(Guardado.Hecho.class, g).captura();
        assertEquals(antes + 1, cuenta("SELECT COUNT(*) FROM embarques"));
        assertTrue(c.embarque().id() > 0);
        assertEquals(2, c.bloques().size());
        assertEquals(14 * 6 * 25, c.piezas(), 1e-9);
        assertTrue(c.mismoContenido(nueva(bloque(idMelga, 10, false), bloque(idMelga2, 4, false))));
        assertFalse(c.bloques().get(0).melga().isEmpty());
        assertInstanceOf(Guardado.SinCambios.class, servicio.guardar(idEmpresa, c, c));
        ResumenEmbarque r = servicio.embarques(idEmpresa).stream().filter(x -> x.id() == c.embarque().id())
                .findFirst().orElseThrow();
        assertEquals(c.piezas(), r.piezas(), 1e-9);
        assertEquals(0, r.abonos());
        // el reparto en SQL (fuente única) suma el peso del embarque
        try (ResultSet rs = real.createStatement().executeQuery("SELECT SUM(" + CalculoCosecha.kgDeBloqueSql("e", "cd")
                + ") FROM embarques e JOIN cosechadetalle cd ON cd.idEmbarques = e.idEmbarques WHERE e.idEmbarques = "
                + c.embarque().id())) {
            rs.next();
            assertEquals(12_345.5, rs.getDouble(1), 1e-6);
        }
    }

    @Test
    void cambioSoloDeCabeceraNoTocaLosBloques() throws Exception {
        CapturaEmbarque c = ((Guardado.Hecho) servicio.guardar(idEmpresa, null, nueva(bloque(idMelga, 10, false))))
                .captura();
        int idBloque = c.bloques().get(0).id();
        Embarque e = c.embarque();
        CapturaEmbarque cambiada = new CapturaEmbarque(new Embarque(e.id(), e.fecha(), 999, e.precio(), e.destino(),
                e.transporte(), e.comprador(), e.chofer(), e.placas(), e.observacion()), c.bloques());
        CapturaEmbarque d = assertInstanceOf(Guardado.Hecho.class, servicio.guardar(idEmpresa, c, cambiada)).captura();
        assertEquals(999, d.embarque().pesoNeto(), 1e-9);
        assertEquals(idBloque, d.bloques().get(0).id());
    }

    @Test
    void conflictoSiOtroLoCambio() throws Exception {
        CapturaEmbarque c = ((Guardado.Hecho) servicio.guardar(idEmpresa, null, nueva(bloque(idMelga, 10, false))))
                .captura();
        real.createStatement().executeUpdate("UPDATE embarques SET PrecioVenta = 9 WHERE idEmbarques = "
                + c.embarque().id());
        CapturaEmbarque mia = new CapturaEmbarque(c.embarque(), List.of(bloque(idMelga, 11, false)));
        Guardado g = servicio.guardar(idEmpresa, c, mia);
        assertEquals(9, assertInstanceOf(Guardado.EnConflicto.class, g).actual().embarque().precio(), 1e-9);
        assertEquals(10 * 6 * 25, servicio.captura(c.embarque().id()).orElseThrow().piezas(), 1e-9);
    }

    @Test
    void ultimoCorteMarcaLaMelga() throws Exception {
        servicio.guardar(idEmpresa, null, nueva(bloque(idMelga, 10, true)));
        assertEquals(1, cuenta("SELECT cosechada FROM melgas WHERE idMelga = " + idMelga));
    }

    @Test
    void altaAtomica() throws Exception {
        int antes = cuenta("SELECT COUNT(*) FROM embarques");
        Bloque malo = new Bloque(0, idMelga, "", 0, "", 0, "", 0, "X".repeat(60), 1, 1, 1, false);
        assertThrows(Exception.class, () -> servicio.guardar(idEmpresa, null, nueva(bloque(idMelga, 10, false), malo)));
        assertEquals(antes, cuenta("SELECT COUNT(*) FROM embarques"));
    }

    @Test
    void noSeBorraConAbonos() throws Exception {
        CapturaEmbarque c = ((Guardado.Hecho) servicio.guardar(idEmpresa, null, nueva(bloque(idMelga, 10, false))))
                .captura();
        int id = c.embarque().id();
        real.createStatement().executeUpdate("INSERT INTO cobranza_embarques (idEmbarques, FechaCobro, Importe) "
                + "VALUES (" + id + ", '2026-12-21', 1500)");
        ErrorNegocio e = assertThrows(ErrorNegocio.class, () -> servicio.eliminar(id));
        assertTrue(e.getMessage().contains("1 abono"), e.getMessage());
        assertEquals(1, cuenta("SELECT COUNT(*) FROM embarques WHERE idEmbarques = " + id));
        real.createStatement().executeUpdate("DELETE FROM cobranza_embarques WHERE idEmbarques = " + id);
        servicio.eliminar(id);
        assertEquals(0, cuenta("SELECT COUNT(*) FROM embarques WHERE idEmbarques = " + id));
        assertEquals(0, cuenta("SELECT COUNT(*) FROM cosechadetalle WHERE idEmbarques = " + id));
    }

    @Test
    void catalogos() throws Exception {
        assertFalse(servicio.tamanos().isEmpty());
        servicio.cultivosPorPieza();
    }
}
