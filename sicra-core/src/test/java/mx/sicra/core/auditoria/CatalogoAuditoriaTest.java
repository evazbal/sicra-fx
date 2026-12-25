package mx.sicra.core.auditoria;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.SQLException;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Sin servidor: el catálogo de tablas, las operaciones y que anotar nunca tumba la operación real. */
class CatalogoAuditoriaTest {

    @Test
    void cadaTablaUnaSolaVezYConNombre() {
        Set<String> vistas = new HashSet<>();
        for (TablaAuditada t : TablaAuditada.TODAS) {
            assertTrue(vistas.add(t.clave()), "repetida: " + t.clave());
            assertTrue(!t.nombre().isBlank() && !t.modulo().isBlank(), t.clave());
        }
        // las 24 que auditaba la pantalla Swing siguen catalogadas
        for (String c : List.of("actividadmelgas", "aplicaciones", "actividades_distribuibles", "embarques",
                "cobranza_embarques", "entradaalmacen", "salidaalmacen", "traspaso_almacen", "devolucionproveedor",
                "sobrantecampo", "ajuste_almacen", "requisicioninsumos", "lotes", "melgas", "usuarios",
                "precioinsumos", "contratosrenta", "rentapredios", "maquinaria_mantenimiento", "ordentecnica",
                "bio_analisis_foliar", "bio_analisis_suelo", "bio_monitoreo_crecimiento_cabecera",
                "bio_seguimiento_nutricional")) {
            assertTrue(vistas.contains(c), c);
        }
        assertEquals(TablaAuditada.TODAS.size(), TablaAuditada.claves().size());
    }

    @Test
    void tablaSinCatalogarSeMuestraConSuClave() {
        TablaAuditada t = TablaAuditada.de("tabla_nueva");
        assertEquals("tabla_nueva", t.nombre());
        assertEquals("tabla_nueva", t.nombreConModulo());
        assertEquals("Actividades de campo · Eventos", TablaAuditada.de("actividadmelgas").nombreConModulo());
        assertEquals("Lotes", TablaAuditada.de("lotes").nombreConModulo());
    }

    @Test
    void operaciones() {
        assertEquals(Operacion.ALTA, Operacion.de("INSERT"));
        assertEquals(Operacion.CAMBIO, Operacion.de("update"));
        assertEquals(Operacion.BAJA, Operacion.de("DELETE"));
        assertNull(Operacion.de("OTRA"));
        assertNull(Operacion.de(null));
        AuditoriaServicio.Movimiento m = new AuditoriaServicio.Movimiento(1, null, 0, "Sistema", "lotes", "UPDATE", "5");
        assertEquals("Cambio", m.operacionNombre());
        assertEquals("Lotes", m.tablaAuditada().nombre());
    }

    @Test
    void anotarSinServidorNoPropagaElError() {
        AuditoriaServicio s = new AuditoriaServicio(() -> {
            throw new SQLException("sin servidor");
        });
        s.registrar(1, "lotes", "UPDATE", 5);   // no lanza
    }
}
