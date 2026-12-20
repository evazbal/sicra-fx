package mx.sicra.core.insumos.catalogo;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import mx.sicra.core.datos.PoolConexiones;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * {@link InsumosCatalogoDAO} contra un servidor real, SOLO con {@code -Dsicra.prueba.host=<host>} (base LOCAL).
 * Todo en UNA transacción que se revierte.
 */
class InsumosCatalogoDAOTest {

    Connection real;
    InsumosCatalogoDAO dao;
    InsumosCatalogoServicio servicio;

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
        dao = new InsumosCatalogoDAO(() -> enTransaccion);
        servicio = new InsumosCatalogoServicio(dao);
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

    private List<Integer> ids(String sql) throws Exception {
        List<Integer> l = new ArrayList<>();
        try (Statement s = real.createStatement(); ResultSet r = s.executeQuery(sql)) {
            while (r.next()) {
                l.add(r.getInt(1));
            }
        }
        return l;
    }

    @Test
    void listarYBuscar() throws Exception {
        var activos = dao.listar(false);
        var todos = dao.listar(true);
        assertFalse(activos.isEmpty());
        assertTrue(todos.size() >= activos.size());
        assertTrue(activos.stream().allMatch(InsumoListado::activo));
        int idNutriente = ids("SELECT i.idInsumos FROM insumos i JOIN nutrientes n ON n.idInsumos = i.idInsumos "
                + "WHERE i.Categoria = 'NUTRIENTE' AND n.N > 0 LIMIT 1").get(0);
        FichaInsumo f = dao.buscar(idNutriente).orElseThrow();
        assertTrue(f.datos().nutrientes().n() > 0);
        assertNotNull(f.ultimoPrecio());
        assertEquals(UnidadMedida.SIN_ESPECIFICAR, dao.unidades().get(0));
        assertTrue(dao.idUnidad("KG") > 0);
        assertFalse(dao.ingredientesActivos().isEmpty());
        assertTrue(dao.candidatosComponente(0).stream().noneMatch(c -> c.id() <= 0));
    }

    /** La derivación del núcleo da lo mismo que la que Pineapple guardó en las mezclas reales. */
    @Test
    void mezclasRealesIgualQuePineapple() throws Exception {
        for (int id : ids("SELECT idInsumos FROM insumos WHERE es_mezcla = 1")) {
            FichaInsumo f = dao.buscar(id).orElseThrow();
            ResultadoMezcla r = servicio.derivar(f.datos().componentes());
            double[] guardado = f.datos().nutrientes().valores();
            double[] derivado = r.nutrientes().valores();
            for (int i = 0; i < 22; i++) {
                assertEquals(guardado[i], derivado[i], 1e-3, "mezcla " + id + " campo " + i);
            }
            assertEquals(f.datos().ingredientes().size(), r.ingredientes().size(), "mezcla " + id + " ingredientes");
            for (ContenidoIA g : f.datos().ingredientes()) {
                ContenidoIA d = r.ingredientes().stream().filter(x -> x.idIngrediente() == g.idIngrediente())
                        .findFirst().orElseThrow();
                assertEquals(g.concentracion().doubleValue(), d.concentracion().doubleValue(), 1e-3);
            }
            assertEquals(f.ultimoPrecio().precio(), r.precioPorKg(), 0.01, "mezcla " + id + " precio");
        }
    }

    @Test
    void altaEdicionBajaYFicha() throws Exception {
        int kg = dao.idUnidad("KG");
        double[] v = new double[22];
        v[0] = 20;
        v[16] = 100;
        var d = new DatosInsumo("ZZ PRUEBA INSUMO", "PRUEBA", CatalogoInsumos.NUTRIENTE, 7, "SOLIDO", kg, null, 1.2, 500,
                6, 0, "Nitratos", 0, Nutrientes.de(v), List.of(), false, List.of());
        int id = servicio.crear(d, 123.45, LocalDate.of(2026, 12, 1)).id();
        FichaInsumo f = dao.buscar(id).orElseThrow();
        assertEquals("ZZ PRUEBA INSUMO", f.datos().nombre());
        assertEquals(20, f.datos().nutrientes().n(), 1e-6);
        assertEquals(123.45, f.ultimoPrecio().precio(), 1e-3);
        assertEquals(LocalDate.of(2026, 12, 1), f.ultimoPrecio().fecha());
        assertTrue(f.activo());

        // Edición con un ingrediente activo; el precio no cambia.
        IngredienteActivo ia = dao.ingredientesActivos().get(0);
        var d2 = new DatosInsumo("ZZ PRUEBA 2", "PRUEBA", CatalogoInsumos.NUTRIENTE, 7, null, kg, "texto", 0, 0, 0, 0,
                "", 1, Nutrientes.de(v), List.of(new ContenidoIA(ia.id(), ia.nombre(), new BigDecimal("2.5"),
                        UnidadIA.PORCENTAJE)), false, List.of());
        servicio.actualizar(id, d2);
        f = dao.buscar(id).orElseThrow();
        assertEquals("ZZ PRUEBA 2", f.datos().nombre());
        assertNull(f.datos().estadoFisico());
        assertEquals(1, f.datos().ingredientes().size());
        assertEquals(UnidadIA.PORCENTAJE, f.datos().ingredientes().get(0).unidad());
        assertEquals(123.45, f.ultimoPrecio().precio(), 1e-3);

        // Mezcla con el insumo nuevo como componente; al editar el componente, la mezcla se re-deriva.
        var m = new DatosInsumo("ZZ MEZCLA", "PRUEBA", CatalogoInsumos.NUTRIENTE, 7, null, 0, null, 0, 0, 0, 0, "", 0,
                null, null, true, List.of(new ComponenteMezcla(id, "ZZ PRUEBA 2", 4, kg, "KG")));
        int idM = servicio.crear(m, 0, null).id();
        FichaInsumo fm = dao.buscar(idM).orElseThrow();
        assertEquals(20, fm.datos().nutrientes().n(), 1e-4);
        assertEquals(123.45, fm.ultimoPrecio().precio(), 1e-3);
        assertEquals(LocalDate.now(), fm.ultimoPrecio().fecha());
        assertEquals(kg, fm.datos().idUnidad());
        assertEquals(List.of("ZZ MEZCLA"), servicio.mezclasQueLoUsan(id));
        v[0] = 30;
        assertEquals(1, servicio.actualizar(id, d2.conNutrientes(Nutrientes.de(v), d2.ingredientes())).mezclasActualizadas());
        assertEquals(30, dao.buscar(idM).orElseThrow().datos().nutrientes().n(), 1e-4);
        assertEquals(1, ids("SELECT COUNT(*) FROM precioinsumos WHERE idInsumos = " + idM).get(0));   // uno por día

        servicio.darDeBaja(id);
        assertFalse(dao.buscar(id).orElseThrow().activo());
        assertTrue(dao.listar(false).stream().noneMatch(x -> x.id() == id));
        assertTrue(dao.listar(true).stream().anyMatch(x -> x.id() == id && !x.activo()));
        servicio.reactivar(id);
        servicio.guardarFichaTecnica(id, "ficha.pdf");
        assertEquals("ficha.pdf", dao.buscar(id).orElseThrow().fichaTecnica());
        servicio.guardarFichaTecnica(id, null);
        assertNull(dao.buscar(id).orElseThrow().fichaTecnica());
    }
}
