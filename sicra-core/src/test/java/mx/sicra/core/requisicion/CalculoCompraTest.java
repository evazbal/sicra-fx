package mx.sicra.core.requisicion;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import mx.sicra.core.servicio.ErrorNegocio;
import org.junit.jupiter.api.Test;

class CalculoCompraTest {

    /** Aplicación 1: 2 kg de UREA y 1 kg de MEZCLA por unidad; aplicación 2: 0.5 kg de KCL. */
    static class Falso implements CalculoCompraRepositorio {
        final Map<Integer, InsumoCompra> insumos = new HashMap<>(Map.of(
                10, new InsumoCompra(10, "UREA", "F", "KG", 0, false, 5, 12.0),
                20, new InsumoCompra(20, "MEZCLA", "F", "KG", 0, true, 1, 30.0),
                30, new InsumoCompra(30, "KCL", "F", "KG", 0, false, 0, 15.0),
                40, new InsumoCompra(40, "ACIDO", "F", "L", 1.25, false, 0, 40.0)));
        List<ComponenteReceta> receta = List.of(new ComponenteReceta(30, "KCL", 600, "G"),
                new ComponenteReceta(40, "ACIDO", 0.32, "L"));   // 0.6 kg + 0.4 kg

        @Override public Map<Integer, Double> requerido(Map<Integer, Double> u) {
            Map<Integer, Double> m = new LinkedHashMap<>();
            if (u.containsKey(1)) {
                m.merge(10, 2 * u.get(1), Double::sum);
                m.merge(20, 1 * u.get(1), Double::sum);
            }
            if (u.containsKey(2)) {
                m.merge(30, 0.5 * u.get(2), Double::sum);
            }
            return m;
        }
        @Override public Map<Integer, InsumoCompra> insumos(Collection<Integer> ids, int idAlmacen) {
            Map<Integer, InsumoCompra> m = new HashMap<>();
            ids.forEach(id -> m.put(id, insumos.get(id)));
            return m;
        }
        @Override public List<ComponenteReceta> receta(int idMezcla) {
            return receta;
        }
    }

    @Test
    void descuentaInventarioYDesglosaLaMezcla() throws Exception {
        CalculoCompra c = new CalculoCompra(new Falso());
        // 3 unidades de la 1 (UREA 6, MEZCLA 3 con 1 en existencia) + 4 de la 2 (KCL 2)
        ResultadoCompra r = c.calcular(List.of(new PedidoCompra(1, 3), new PedidoCompra(2, 4)), 1, false);
        Map<String, RenglonCompra> por = new HashMap<>();
        r.renglones().forEach(x -> por.put(x.insumo() + x.nivel(), x));
        assertEquals(1.0, por.get("UREA0").compra(), 1e-9);                 // 6 − 5
        // falta 2 kg de mezcla → 1.2 kg KCL + 0.8 kg ácido (= 0.64 L)
        assertEquals(2 + 1.2, por.get("KCL0").requerido(), 1e-9);
        assertEquals(0.64, por.get("ACIDO0").compra(), 1e-9);
        assertEquals(3.0, por.get("MEZCLA1").requerido(), 1e-9);
        assertNull(por.get("MEZCLA1").compra());
        assertEquals(1.2, por.get("KCL2").requerido(), 1e-9);
        assertTrue(por.get("MEZCLA1").nota().contains("2.00"));
        assertEquals(12.0 + 3.2 * 15 + 0.64 * 40, r.importeTotal(), 1e-9);
        // la mezcla va en bloque (mezcla + componentes) y en orden alfabético por bloque
        assertEquals(List.of("ACIDO", "KCL", "MEZCLA", "KCL", "ACIDO", "UREA"),
                r.renglones().stream().map(RenglonCompra::insumo).toList());
    }

    @Test
    void ignorandoInventarioYMezclaSinMasa() throws Exception {
        Falso f = new Falso();
        f.receta = List.of(new ComponenteReceta(30, "KCL", 2, "PZA"));
        ResultadoCompra r = new CalculoCompra(f).calcular(List.of(new PedidoCompra(1, 1), new PedidoCompra(1, 1)), 0,
                true);
        RenglonCompra mezcla = r.renglones().stream().filter(x -> x.insumo().equals("MEZCLA")).findFirst().orElseThrow();
        assertEquals(0, mezcla.nivel());                    // se compra como insumo normal
        assertEquals(2.0, mezcla.compra(), 1e-9);           // unidades sumadas: 2
        assertNull(mezcla.existencia());
        assertTrue(mezcla.nota().startsWith("mezcla sin desglosar"));
        assertEquals(4.0, r.renglones().stream().filter(x -> x.insumo().equals("UREA")).findFirst().orElseThrow()
                .compra(), 1e-9);                           // sin descontar las 5 de existencia
    }

    @Test
    void reglasDeLaRequisicion() {
        assertThrows(ErrorNegocio.class, () -> RequisicionServicio.validarPedidos(List.of()));
        assertThrows(ErrorNegocio.class, () -> RequisicionServicio.validarPedidos(List.of(new PedidoCompra(1, 0))));
        assertThrows(ErrorNegocio.class, () -> RequisicionServicio.validarPedidos(
                List.of(new PedidoCompra(1, 1), new PedidoCompra(1, 2))));
        assertThrows(ErrorNegocio.class, () -> RequisicionServicio.validarDescripcion("  "));
        assertThrows(ErrorNegocio.class, () -> RequisicionServicio.validarDescripcion("x".repeat(251)));
        assertEquals("COMPRA ENERO", RequisicionServicio.validarDescripcion(" compra enero "));
    }
}
