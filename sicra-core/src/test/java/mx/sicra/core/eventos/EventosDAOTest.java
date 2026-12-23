package mx.sicra.core.eventos;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.ResultSet;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import mx.sicra.core.datos.PoolConexiones;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** {@link EventosDAO} contra la base LOCAL, en una transacción que se revierte. */
class EventosDAOTest {

    Connection real;
    EventosDAO dao;
    mx.sicra.core.datos.ProveedorConexion prov;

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
        prov = () -> enTransaccion;
        dao = new EventosDAO(prov);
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

    private double uno(String sql) throws Exception {
        try (ResultSet rs = real.createStatement().executeQuery(sql)) {
            return rs.next() ? rs.getDouble(1) : 0;
        }
    }

    /** Los importes de la captura = los de la vista de mano de obra y Σ precio × cantidad × unidades de insumos. */
    @Test
    void importesIgualesALaBase() throws Exception {
        List<Integer> ids = new ArrayList<>();
        try (ResultSet rs = real.createStatement().executeQuery("SELECT am.idActividadMelga FROM actividadmelgas am "
                + "WHERE EXISTS (SELECT 1 FROM aplicacionesactividades x WHERE x.idActividadMelga = am.idActividadMelga) "
                + "AND EXISTS (SELECT 1 FROM manoobraactividad m WHERE m.idActividadMelga = am.idActividadMelga) "
                + "ORDER BY am.idActividadMelga DESC LIMIT 40")) {
            while (rs.next()) {
                ids.add(rs.getInt(1));
            }
        }
        assumeTrue(!ids.isEmpty(), "sin actividades con aplicaciones");
        for (int id : ids) {
            CapturaActividad c = dao.captura(id);
            assertEquals(uno("SELECT IFNULL(SUM(Importe), 0) FROM v_mano_obra_actividad WHERE idActividadMelga = " + id),
                    c.totalManoObra(), 0.01, "mano de obra " + id);
            double insumos = c.totalInsumos() + c.aplicaciones().stream()
                    .flatMap(a -> a.insumos().stream()).mapToDouble(RenglonInsumoCampo::importe).sum();
            assertEquals(uno("SELECT IFNULL(SUM(p.precio * ia.Cantidad * ia.UnidadesAplicadas), 0) "
                    + "FROM insumosactividad ia JOIN precioinsumos p ON p.idPrecioInsumos = ia.idPrecio "
                    + "WHERE ia.idActividadMelga = " + id), insumos, 0.01, "insumos " + id);
            assertEquals(uno("SELECT COUNT(*) FROM aplicacionesactividades WHERE idActividadMelga = " + id),
                    c.aplicaciones().size());
        }
    }

    /** Alta con los tres bloques, cambio (unidades, quitar y agregar) y baja, en transacción. */
    @Test
    void altaCambioYBaja() throws Exception {
        int idMelga, idActividad, idEmp, idSal, idPre, idIns, idPreIns, idApl;
        try (ResultSet rs = real.createStatement().executeQuery("SELECT idMelga, idActividades FROM actividadmelgas "
                + "ORDER BY idActividadMelga DESC LIMIT 1")) {
            assumeTrue(rs.next());
            idMelga = rs.getInt(1);
            idActividad = rs.getInt(2);
        }
        try (ResultSet rs = real.createStatement().executeQuery("SELECT idEmpleado, idInsumos, idPrecioInsumos "
                + "FROM manoobraactividad ORDER BY idManoObraActividad DESC LIMIT 1")) {
            assumeTrue(rs.next());
            idEmp = rs.getInt(1);
            idSal = rs.getInt(2);
            idPre = rs.getInt(3);
        }
        try (ResultSet rs = real.createStatement().executeQuery("SELECT idInsumos, idPrecio FROM insumosactividad "
                + "WHERE IdAplicacion = 0 AND UnidadesAplicadas = 1 ORDER BY idInsumosActividad DESC LIMIT 1")) {
            assumeTrue(rs.next());
            idIns = rs.getInt(1);
            idPreIns = rs.getInt(2);
        }
        try (ResultSet rs = real.createStatement().executeQuery("SELECT idAplicaciones FROM aplicacionesactividades "
                + "ORDER BY idAplicacionesActividades DESC LIMIT 1")) {
            assumeTrue(rs.next());
            idApl = rs.getInt(1);
        }
        List<RenglonInsumoCampo> deApl = dao.insumosDeAplicacion(idApl, 2);
        assumeTrue(!deApl.isEmpty() && deApl.stream().allMatch(i -> i.idPrecio() > 0));
        CapturaActividad c = new CapturaActividad(
                List.of(new RenglonPersona(0, idEmp, "", idSal, "", idPre, 0, 1.5, false)),
                List.of(new RenglonInsumoCampo(0, idIns, "", "", idPreIns, 0, 3, 1, 0)),
                List.of(new RenglonAplicacion(0, idApl, "", 2, 10, deApl)));
        int siguiente = dao.siguienteBoleta();
        int[] r = dao.crear(idMelga, new CabeceraActividad(LocalDate.now(), idActividad, siguiente, "prueba", 10),
                c, true);
        assertEquals(siguiente, r[1]);
        CapturaActividad leida = dao.captura(r[0]);
        assertEquals(1, leida.personas().size());
        assertEquals(1.5, leida.personas().get(0).unidades(), 1e-9);
        assertEquals(1, leida.insumos().size());
        assertEquals(deApl.size(), leida.aplicaciones().get(0).insumos().size());
        assertEquals(10, dao.actividad(r[0]).orElseThrow().status());
        // la boleta ya existe: otra alta «sugerida» con la misma toma la siguiente
        int[] r2 = dao.crear(idMelga, new CabeceraActividad(LocalDate.now(), idActividad, siguiente, "", 1), c, true);
        assertEquals(siguiente + 1, r2[1]);

        // cambio: unidades de la persona y de la aplicación; se quita el insumo y se agrega otro
        RenglonPersona p = leida.personas().get(0).conUnidades(2, true);
        RenglonAplicacion a = leida.aplicaciones().get(0).conUnidades(4);
        CapturaActividad cambio = new CapturaActividad(List.of(p),
                List.of(new RenglonInsumoCampo(0, idIns, "", "", idPreIns, 0, 7, 1, 0)), List.of(a));
        dao.actualizar(r[0], new CabeceraActividad(LocalDate.now(), idActividad, siguiente, "cambio", 1), cambio);
        CapturaActividad tras = dao.captura(r[0]);
        assertEquals(2, tras.personas().get(0).unidades(), 1e-9);
        assertTrue(tras.personas().get(0).porTarea());
        assertEquals(p.id(), tras.personas().get(0).id());
        assertEquals(7, tras.insumos().get(0).cantidad(), 1e-9);
        assertFalse(tras.insumos().get(0).id() == leida.insumos().get(0).id());
        assertTrue(tras.aplicaciones().get(0).insumos().stream().allMatch(i -> i.fraccion() == 4));
        assertEquals("cambio", dao.actividad(r[0]).orElseThrow().observaciones());

        // quitar la aplicación borra sus insumos
        dao.actualizar(r[0], new CabeceraActividad(LocalDate.now(), idActividad, siguiente, "", 1),
                new CapturaActividad(tras.personas(), tras.insumos(), List.of()));
        assertEquals(0, uno("SELECT COUNT(*) FROM insumosactividad WHERE IdAplicacion <> 0 AND idActividadMelga = "
                + r[0]), 0);

        dao.eliminar(r[0]);
        assertTrue(dao.actividad(r[0]).isEmpty());
        assertEquals(0, uno("SELECT COUNT(*) FROM manoobraactividad WHERE idActividadMelga = " + r[0]), 0);
        assertEquals(2, dao.eliminarPorBoleta(siguiente + 1) + 1);
    }

    /** Aplicación Múltiple: una actividad por melga con la misma boleta; lo guardado suma lo capturado. */
    @Test
    void aplicacionMultipleSumaLoCapturado() throws Exception {
        int idLote, idActividad, idEmp, idSal, idPre, idIns, idPreIns, idApl;
        try (ResultSet rs = real.createStatement().executeQuery("SELECT m.idLote FROM melgas m WHERE m.Status = 1 "
                + "AND COALESCE(m.Implicita, 0) = 0 AND COALESCE(m.distribuible, 0) = 0 AND m.NoPlantas > 0 "
                + "GROUP BY m.idLote HAVING COUNT(*) >= 3 ORDER BY m.idLote DESC LIMIT 1")) {
            assumeTrue(rs.next());
            idLote = rs.getInt(1);
        }
        try (ResultSet rs = real.createStatement().executeQuery("SELECT idActividades FROM actividadmelgas "
                + "ORDER BY idActividadMelga DESC LIMIT 1")) {
            assumeTrue(rs.next());
            idActividad = rs.getInt(1);
        }
        try (ResultSet rs = real.createStatement().executeQuery("SELECT idEmpleado, idInsumos, idPrecioInsumos "
                + "FROM manoobraactividad ORDER BY idManoObraActividad DESC LIMIT 1")) {
            assumeTrue(rs.next());
            idEmp = rs.getInt(1);
            idSal = rs.getInt(2);
            idPre = rs.getInt(3);
        }
        try (ResultSet rs = real.createStatement().executeQuery("SELECT idInsumos, idPrecio FROM insumosactividad "
                + "WHERE IdAplicacion = 0 AND UnidadesAplicadas = 1 ORDER BY idInsumosActividad DESC LIMIT 1")) {
            assumeTrue(rs.next());
            idIns = rs.getInt(1);
            idPreIns = rs.getInt(2);
        }
        try (ResultSet rs = real.createStatement().executeQuery("SELECT idAplicaciones FROM aplicacionesactividades "
                + "ORDER BY idAplicacionesActividades DESC LIMIT 1")) {
            assumeTrue(rs.next());
            idApl = rs.getInt(1);
        }
        var servicio = new AplicacionMultipleServicio(dao, new mx.sicra.core.melgas.MelgasSeleccionDAO(prov));
        var reales = servicio.melgas(idLote).stream().filter(m -> !m.distribuible() && m.plantas() > 0).limit(3)
                .toList();
        assumeTrue(reales.size() == 3);
        RenglonAplicacion apl;
        try {
            apl = servicio.aplicacion(idApl, "", 100, 6);
        } catch (mx.sicra.core.servicio.ErrorNegocio e) {
            org.junit.jupiter.api.Assumptions.abort("la aplicación tiene insumos sin precio");
            return;
        }
        double tarifa = uno("SELECT precio FROM precioinsumos WHERE idPrecioInsumos = " + idPre);
        double precioIns = uno("SELECT precio FROM precioinsumos WHERE idPrecioInsumos = " + idPreIns);
        CapturaActividad total = new CapturaActividad(
                List.of(new RenglonPersona(0, idEmp, "P", idSal, "S", idPre, tarifa, 3, false)),
                List.of(new RenglonInsumoCampo(0, idIns, "I", "", idPreIns, precioIns, 40, 1, 0)), List.of(apl));
        int boleta = dao.siguienteBoleta();
        var p = servicio.procesar(idLote, new CabeceraActividad(LocalDate.now(), idActividad, boleta, "AM.:> prueba",
                1), List.of(DestinoMultiple.completa(reales.get(0).id()), new DestinoMultiple(reales.get(1).id(), 50),
                DestinoMultiple.completa(reales.get(2).id())), total, LocalDate.now(), true);
        assertEquals(3, p.ids().size());
        String ids = p.ids().stream().map(String::valueOf).collect(java.util.stream.Collectors.joining(","));
        assertEquals(3, uno("SELECT COUNT(*) FROM actividadmelgas WHERE Boleta = " + p.boleta()), 0);
        assertEquals(total.totalManoObra(), uno("SELECT SUM(Importe) FROM v_mano_obra_actividad "
                + "WHERE idActividadMelga IN (" + ids + ")"), 0.01);
        assertEquals(3.0, uno("SELECT SUM(UnidadesRealizadas) FROM manoobraactividad WHERE idActividadMelga IN ("
                + ids + ")"), 1e-6);
        assertEquals(40.0, uno("SELECT SUM(Cantidad * UnidadesAplicadas) FROM insumosactividad WHERE IdAplicacion = 0 "
                + "AND idActividadMelga IN (" + ids + ")"), 1e-6);
        assertEquals(6.0, uno("SELECT SUM(UnidadesAplicadas) FROM aplicacionesactividades WHERE idActividadMelga IN ("
                + ids + ")"), 1e-6);
        double insumosApl = apl.insumos().stream().mapToDouble(RenglonInsumoCampo::importe).sum();
        assertEquals(total.totalInsumos() + insumosApl, uno("SELECT SUM(p.precio * ia.Cantidad * ia.UnidadesAplicadas) "
                + "FROM insumosactividad ia JOIN precioinsumos p ON p.idPrecioInsumos = ia.idPrecio "
                + "WHERE ia.idActividadMelga IN (" + ids + ")"), 0.01);
    }
}
