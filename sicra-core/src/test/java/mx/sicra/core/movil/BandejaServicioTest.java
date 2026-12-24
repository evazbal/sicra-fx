package mx.sicra.core.movil;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Savepoint;
import java.sql.Statement;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import mx.sicra.core.datos.PoolConexiones;
import mx.sicra.core.eventos.EventoEspecial;
import mx.sicra.core.servicio.ErrorNegocio;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * {@link BandejaServicio} contra la base LOCAL, todo dentro de una transacción que se revierte. Arma un reporte de
 * prueba (2 melgas del mismo lote, 1 persona con salario, 1 insumo con precio y, si hay, 1 aplicación del programa) y
 * revisa que validar reparta TODO por plantas (mismo criterio que Aplicación Múltiple).
 */
class BandejaServicioTest {

    static final LocalDate HOY = LocalDate.of(2026, 12, 24);

    Connection real;
    BandejaServicio servicio;
    int idReporte;
    int idM1, idM2, pl1, pl2, idApl;
    double jornales = 3, cantidad = 10, unidadesApl = 4;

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
        servicio = new BandejaServicio(() -> simulada, null);
        int idLote = 0, idPrograma = 0;
        try (ResultSet rs = real.createStatement().executeQuery("SELECT l.idLote, IFNULL(l.idProgNut, 0) FROM lotes l "
                + "JOIN melgas m ON m.idLote = l.idLote AND m.Status = 1 AND m.NoPlantas > 0 "
                + "AND m.Identificacion <> 'DISTRIBUIBLE' GROUP BY l.idLote HAVING COUNT(*) >= 2 "
                + "ORDER BY (IFNULL(l.idProgNut, 0) > 0) DESC, l.idLote DESC LIMIT 1")) {
            assumeTrue(rs.next(), "sin lote con dos melgas con plantas");
            idLote = rs.getInt(1);
            idPrograma = rs.getInt(2);
        }
        try (ResultSet rs = real.createStatement().executeQuery("SELECT idMelga, NoPlantas FROM melgas WHERE idLote = "
                + idLote + " AND Status = 1 AND NoPlantas > 0 AND Identificacion <> 'DISTRIBUIBLE' "
                + "ORDER BY NoPlantas LIMIT 2")) {
            rs.next();
            idM1 = rs.getInt(1);
            pl1 = rs.getInt(2);
            rs.next();
            idM2 = rs.getInt(1);
            pl2 = rs.getInt(2);
        }
        int idAct = uno("SELECT a.idActividades FROM actividades a JOIN catinversion k ON k.idCatInversion = a.idCatInversion WHERE a.StatusActivo = 1 AND k.StatusActivo = 1 AND k.Distribuible = 0 ORDER BY a.idActividades LIMIT 1");
        int idUsr = uno("SELECT idUsuario FROM usuarios ORDER BY idUsuario LIMIT 1");
        int idEmp = uno("SELECT idEmpleado FROM personal ORDER BY idEmpleado LIMIT 1");
        int[] sal = dos("SELECT i.idInsumos, p.idPrecioInsumos FROM insumos i JOIN precioinsumos p ON p.idInsumos = "
                + "i.idInsumos WHERE i.Categoria = 'MANO DE OBRA' ORDER BY p.fecha DESC LIMIT 1");
        int[] ins = dos("SELECT i.idInsumos, p.idPrecioInsumos FROM insumos i JOIN precioinsumos p ON p.idInsumos = "
                + "i.idInsumos WHERE i.Categoria <> 'MANO DE OBRA' ORDER BY p.fecha DESC LIMIT 1");
        idApl = idPrograma <= 0 ? 0 : unoO("SELECT a.idAplicaciones FROM aplicaciones a WHERE a.idPrograma = "
                + idPrograma + " AND EXISTS (SELECT 1 FROM aplicaciones_detalles d WHERE d.idAplicaciones = "
                + "a.idAplicaciones) AND NOT EXISTS (SELECT 1 FROM aplicaciones_detalles d WHERE d.idAplicaciones = "
                + "a.idAplicaciones AND NOT EXISTS (SELECT 1 FROM precioinsumos x WHERE x.idInsumos = d.idInsumos)) "
                + "ORDER BY a.idAplicaciones LIMIT 1");
        try (PreparedStatement ps = real.prepareStatement("INSERT INTO movil_actividad_reportada (idUsuario, idMelga, "
                + "idActividades, FechaActividad, Observaciones) VALUES (?, ?, ?, '2026-12-20', 'PRUEBA BANDEJA')",
                Statement.RETURN_GENERATED_KEYS)) {
            ps.setInt(1, idUsr);
            ps.setInt(2, idM1);
            ps.setInt(3, idAct);
            ps.executeUpdate();
            try (ResultSet k = ps.getGeneratedKeys()) {
                k.next();
                idReporte = k.getInt(1);
            }
        }
        ejecutar("INSERT INTO movil_reporte_melga (idReporte, idMelga, proporcion) VALUES (" + idReporte + ", " + idM1
                + ", 100), (" + idReporte + ", " + idM2 + ", 50)");
        ejecutar("INSERT INTO movil_reporte_personal (idReporte, idEmpleado, idInsumos, idPrecioInsumos, jornales) "
                + "VALUES (" + idReporte + ", " + idEmp + ", " + sal[0] + ", " + sal[1] + ", " + jornales + ")");
        ejecutar("INSERT INTO movil_reporte_insumo (idReporte, idInsumos, idPrecio, Cantidad) VALUES (" + idReporte
                + ", " + ins[0] + ", " + ins[1] + ", " + cantidad + ")");
        if (idApl > 0) {
            ejecutar("INSERT INTO movil_reporte_aplicacion (idReporte, idAplicaciones, unidades) VALUES (" + idReporte
                    + ", " + idApl + ", " + unidadesApl + ")");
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

    @Test
    void validarRepartePorPlantas() throws Exception {
        DetalleReporte d = servicio.detalle(idReporte).orElseThrow();
        assertEquals(2, d.melgas().size());
        double eq1 = pl1 * 1.0, eq2 = pl2 * 0.5, f1 = eq1 / (eq1 + eq2), f2 = eq2 / (eq1 + eq2);
        List<BandejaServicio.Parte> partes = BandejaServicio.reparto(d.melgas());
        assertEquals(1.0, partes.stream().mapToDouble(BandejaServicio.Parte::fraccion).sum(), 1e-9);
        BandejaServicio.Validacion.Hecha h = assertInstanceOf(BandejaServicio.Validacion.Hecha.class,
                servicio.validar(idReporte, d, 1, EventoEspecial.SIEMBRA, HOY));
        assertEquals(2, h.ids().size());
        for (int i = 0; i < 2; i++) {
            int idAM = h.ids().get(i);
            int idMelga = uno("SELECT idMelga FROM actividadmelgas WHERE idActividadMelga = " + idAM);
            double f = idMelga == idM1 ? f1 : f2;
            assertEquals(h.boleta(), uno("SELECT Boleta FROM actividadmelgas WHERE idActividadMelga = " + idAM));
            assertEquals(EventoEspecial.SIEMBRA.status(), uno("SELECT Status FROM actividadmelgas WHERE "
                    + "idActividadMelga = " + idAM));
            assertEquals(f * jornales, num("SELECT UnidadesRealizadas FROM manoobraactividad WHERE idActividadMelga = "
                    + idAM), 1e-6, "mano de obra por plantas");
            assertEquals(f, num("SELECT UnidadesAplicadas FROM insumosactividad WHERE idAplicacion = 0 AND "
                    + "idActividadMelga = " + idAM), 1e-6, "insumo a mano por PLANTAS");
            assertEquals(cantidad, num("SELECT Cantidad FROM insumosactividad WHERE idAplicacion = 0 AND "
                    + "idActividadMelga = " + idAM), 1e-9);
            if (idApl > 0) {
                assertEquals(f * unidadesApl, num("SELECT UnidadesAplicadas FROM aplicacionesactividades WHERE "
                        + "idActividadMelga = " + idAM), 1e-6, "aplicación por plantas");
            }
        }
        DetalleReporte despues = servicio.detalle(idReporte).orElseThrow();
        assertEquals(EstadoReporte.VALIDADA, despues.reporte().estado());
        assertEquals(h.boleta(), despues.reporte().boleta());
        assertEquals(EventoEspecial.SIEMBRA.status(), despues.reporte().statusAplicado());
        assertThrows(ErrorNegocio.class, () -> servicio.validar(idReporte, null, 1, null, HOY));
    }

    @Test
    void guardarSoloLoCambiadoYConflicto() throws Exception {
        DetalleReporte d = servicio.detalle(idReporte).orElseThrow();
        assertInstanceOf(BandejaServicio.Guardado.SinCambios.class, servicio.guardar(d, d));
        List<MelgaReportada> m = new ArrayList<>(d.melgas());
        m.set(0, m.get(0).conPorcentaje(80));
        List<PersonaReportada> p = new ArrayList<>(d.personas());
        p.set(0, p.get(0).conJornales(2.5));
        DetalleReporte nuevo = d.con(m, p, List.of(), d.aplicaciones());
        BandejaServicio.Guardado.Hecho h = assertInstanceOf(BandejaServicio.Guardado.Hecho.class,
                servicio.guardar(d, nuevo));
        assertTrue(h.detalle().insumos().isEmpty());
        assertEquals(2.5, h.detalle().personas().get(0).jornales(), 0);
        assertTrue(h.detalle().melgas().stream().anyMatch(x -> x.porcentaje() == 80));
        // lo de antes ya no es lo de la base: conflicto al guardar y al validar
        assertInstanceOf(BandejaServicio.Guardado.EnConflicto.class, servicio.guardar(d, nuevo));
        assertInstanceOf(BandejaServicio.Validacion.EnConflicto.class,
                servicio.validar(idReporte, d, 1, EventoEspecial.NINGUNO, HOY));
        // reglas de la edición
        List<MelgaReportada> mal = new ArrayList<>(h.detalle().melgas());
        mal.set(0, mal.get(0).conPorcentaje(0));
        DetalleReporte malo = h.detalle().con(mal, h.detalle().personas(), List.of(), h.detalle().aplicaciones());
        assertThrows(ErrorNegocio.class, () -> servicio.guardar(h.detalle(), malo));
    }

    @Test
    void validarExigeSalarioYRechazar() throws Exception {
        ejecutar("UPDATE movil_reporte_personal SET idInsumos = NULL, idPrecioInsumos = NULL WHERE idReporte = "
                + idReporte);
        ErrorNegocio e = assertThrows(ErrorNegocio.class,
                () -> servicio.validar(idReporte, null, 1, EventoEspecial.NINGUNO, HOY));
        assertTrue(e.getMessage().contains("salario"), e.getMessage());
        assertEquals(EstadoReporte.PENDIENTE, servicio.detalle(idReporte).orElseThrow().reporte().estado());
        assertThrows(ErrorNegocio.class, () -> servicio.rechazar(idReporte, "  ", 1));
        servicio.rechazar(idReporte, "Faltó la melga 3", 1);
        DetalleReporte r = servicio.detalle(idReporte).orElseThrow();
        assertEquals(EstadoReporte.RECHAZADA, r.reporte().estado());
        assertEquals("Faltó la melga 3", r.reporte().motivoRechazo());
        assertThrows(ErrorNegocio.class, () -> servicio.rechazar(idReporte, "otra vez", 1));
    }

    private void ejecutar(String sql) throws Exception {
        try (Statement st = real.createStatement()) {
            st.executeUpdate(sql);
        }
    }

    private int uno(String sql) throws Exception {
        try (ResultSet rs = real.createStatement().executeQuery(sql)) {
            assumeTrue(rs.next(), "sin datos: " + sql);
            return rs.getInt(1);
        }
    }

    private int unoO(String sql) throws Exception {
        try (ResultSet rs = real.createStatement().executeQuery(sql)) {
            return rs.next() ? rs.getInt(1) : 0;
        }
    }

    private int[] dos(String sql) throws Exception {
        try (ResultSet rs = real.createStatement().executeQuery(sql)) {
            assumeTrue(rs.next(), "sin datos: " + sql);
            return new int[]{rs.getInt(1), rs.getInt(2)};
        }
    }

    private double num(String sql) throws Exception {
        try (ResultSet rs = real.createStatement().executeQuery(sql)) {
            assertTrue(rs.next(), "sin renglón: " + sql);
            return rs.getDouble(1);
        }
    }
}
