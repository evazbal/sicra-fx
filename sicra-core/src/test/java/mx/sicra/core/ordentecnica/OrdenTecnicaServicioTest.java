package mx.sicra.core.ordentecnica;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.ResultSet;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import mx.sicra.core.datos.PoolConexiones;
import mx.sicra.core.melgas.MelgaElegible;
import mx.sicra.core.melgas.MelgasSeleccionDAO;
import mx.sicra.core.melgas.MelgasSeleccionRepositorio;
import mx.sicra.core.servicio.ErrorNegocio;
import org.junit.jupiter.api.Test;

class OrdenTecnicaServicioTest {

    static final LocalDate HOY = LocalDate.of(2026, 12, 22);

    static MelgaElegible melga(int id, String nombre, int plantas, boolean distribuible) {
        return new MelgaElegible(id, nombre, 9, "LOTE", "P", "2026", 1, "PIÑA", 1, plantas, HOY, false, distribuible,
                false, false);
    }

    static final List<MelgaElegible> LOTE = List.of(melga(1, "A-10", 500, false), melga(2, "A-2", 300, false),
            melga(3, "DISTRIBUIBLE", 1, true));

    static class Falso implements OrdenTecnicaRepositorio {
        final List<OrdenTecnica> guardadas = new ArrayList<>();

        @Override public List<OrdenTecnica> ordenes(int idLote) {
            return guardadas;
        }
        @Override public Optional<OrdenTecnica> orden(int folio) {
            return guardadas.stream().filter(o -> o.folio() == folio).findFirst();
        }
        @Override public boolean aplicacionDelLote(int idAplicacion, int idLote) {
            return idAplicacion == 850;
        }
        @Override public int crear(OrdenTecnica o) {
            int folio = 100 + guardadas.size();
            guardadas.add(new OrdenTecnica(folio, o.idLote(), o.idAplicacion(), "FOLIAR", o.fecha(), o.tanques(),
                    o.observaciones(), o.melgas(), o.plantas()));
            return folio;
        }
        @Override public List<OrdenDeEmpresa> ordenesDeLaEmpresa(int idEmpresa) {
            return guardadas.stream().map(o -> new OrdenDeEmpresa(o, "LOTE")).toList();
        }
        @Override public boolean eliminar(int folio, int idEmpresa) {
            return idEmpresa == 8 && guardadas.removeIf(o -> o.folio() == folio);
        }
    }

    static MelgasSeleccionRepositorio melgas() {
        return new MelgasSeleccionRepositorio() {
            @Override public List<MelgaElegible> listar(int idLote, boolean cerrados) {
                return LOTE;
            }
            @Override public Optional<MelgaElegible> buscar(int idMelga) {
                return Optional.empty();
            }
        };
    }

    @Test
    void reglasYTextoDeMelgas() throws Exception {
        OrdenTecnicaServicio s = new OrdenTecnicaServicio(new Falso(), melgas());
        // sin la DISTRIBUIBLE y en orden natural (A-2 antes que A-10)
        assertEquals(List.of("A-2", "A-10"), s.melgas(9).stream().map(MelgaElegible::nombre).toList());
        assertThrows(ErrorNegocio.class, () -> s.crear(9, null, 850, 5, "", List.of(1)));
        assertThrows(ErrorNegocio.class, () -> s.crear(9, HOY, 0, 5, "", List.of(1)));
        assertThrows(ErrorNegocio.class, () -> s.crear(9, HOY, 850, 0, "", List.of(1)));
        assertThrows(ErrorNegocio.class, () -> s.crear(9, HOY, 850, 5, "", List.of()));
        assertThrows(ErrorNegocio.class, () -> s.crear(9, HOY, 851, 5, "", List.of(1)));   // de otro programa
        assertThrows(ErrorNegocio.class, () -> s.crear(9, HOY, 850, 5, "", List.of(3)));   // la DISTRIBUIBLE no
        assertThrows(ErrorNegocio.class, () -> s.crear(9, HOY, 850, 5, "x".repeat(257), List.of(1)));
        // una orden a futuro sí (es la instrucción para aplicar)
        OrdenTecnica o = s.crear(9, HOY.plusDays(3), 850, 7.5, " lavar tanque ", List.of(1, 2));
        assertEquals(100, o.folio());
        assertEquals("A-2, A-10", o.melgas());
        assertEquals(800, o.plantas());
        assertEquals("LAVAR TANQUE", o.observaciones());
        // baja: solo de la empresa y una sola vez
        assertThrows(ErrorNegocio.class, () -> s.eliminar(100, 9));
        s.eliminar(100, 8);
        assertEquals(0, s.ordenesDeLaEmpresa(8).size());
        assertThrows(ErrorNegocio.class, () -> s.eliminar(100, 8));
        assertThrows(ErrorNegocio.class, () -> s.eliminar(0, 8));
    }

    /** Alta contra la base local en una transacción que se revierte; se lee igual que se guardó. */
    @Test
    void altaContraLaBase() throws Exception {
        String host = System.getProperty("sicra.prueba.host");
        assumeTrue(host != null && !host.isBlank(), "sin -Dsicra.prueba.host");
        PoolConexiones.asegurar(host);
        Connection real = PoolConexiones.obtenerConexion();
        real.setAutoCommit(false);
        try {
            Connection tx = (Connection) Proxy.newProxyInstance(getClass().getClassLoader(),
                    new Class<?>[]{Connection.class}, (p, m, args) -> switch (m.getName()) {
                        case "close", "commit", "setAutoCommit", "rollback" -> null;
                        case "getAutoCommit" -> false;
                        default -> m.invoke(real, args);
                    });
            int idLote, idApl;
            try (ResultSet r = real.createStatement().executeQuery("SELECT l.idLote, a.idAplicaciones FROM lotes l "
                    + "JOIN aplicaciones a ON a.idPrograma = l.idProgNut JOIN melgas m ON m.idLote = l.idLote "
                    + "AND m.Status = 1 AND COALESCE(m.distribuible, 0) = 0 ORDER BY l.idLote DESC LIMIT 1")) {
                assumeTrue(r.next());
                idLote = r.getInt(1);
                idApl = r.getInt(2);
            }
            OrdenTecnicaServicio s = new OrdenTecnicaServicio(new OrdenTecnicaDAO(() -> tx),
                    new MelgasSeleccionDAO(() -> tx));
            List<MelgaElegible> ms = s.melgas(idLote);
            assumeTrue(!ms.isEmpty());
            int antes = s.ordenes(idLote).size();
            OrdenTecnica o = s.crear(idLote, HOY, idApl, 3, "prueba", List.of(ms.get(0).id()));
            assertEquals(antes + 1, s.ordenes(idLote).size());
            assertEquals(o.folio(), s.ordenes(idLote).get(0).folio());     // la más reciente arriba
            assertEquals(ms.get(0).nombre(), o.melgas());
            assertEquals(ms.get(0).plantas(), o.plantas());
            assertEquals(3, o.tanques(), 1e-9);
            assertEquals(false, o.aplicacion().isEmpty());
            int idEmp;
            try (ResultSet r = real.createStatement().executeQuery("SELECT idEmpresa FROM aplicaciones WHERE "
                    + "idAplicaciones = " + idApl)) {
                r.next();
                idEmp = r.getInt(1);
            }
            var deEmpresa = s.ordenesDeLaEmpresa(idEmp);
            assertEquals(o.folio(), deEmpresa.get(0).orden().folio());
            assertEquals(false, deEmpresa.get(0).lote().isEmpty());
            assertThrows(ErrorNegocio.class, () -> s.eliminar(o.folio(), idEmp + 100000));   // de otra empresa no
            s.eliminar(o.folio(), idEmp);
            assertEquals(antes, s.ordenes(idLote).size());
        } finally {
            real.rollback();
            real.setAutoCommit(true);
            real.close();
            PoolConexiones.cerrar();
        }
    }
}
