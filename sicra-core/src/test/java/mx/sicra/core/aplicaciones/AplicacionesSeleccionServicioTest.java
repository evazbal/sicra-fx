package mx.sicra.core.aplicaciones;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Reglas del selector de aplicación, con un repositorio en memoria. */
class AplicacionesSeleccionServicioTest {

    static final LocalDate HOY = LocalDate.of(2026, 12, 20);

    static AplicacionElegible ap(int id, LocalDate f, int insumos, int sinPrecio) {
        return new AplicacionElegible(id, "APLICACION " + id, f, "", insumos, sinPrecio, 100.0 * id);
    }

    final List<AplicacionElegible> datos = List.of(
            ap(1, HOY.minusDays(20), 3, 0),
            ap(2, HOY.minusDays(5), 0, 0),        // sin insumos: la más cercana, pero no se sugiere
            ap(3, HOY.plusDays(7), 2, 1),
            ap(4, HOY.minusDays(7), 2, 0),
            ap(5, HOY.plusDays(30), 4, 0));

    AplicacionesSeleccionServicio servicio() {
        return new AplicacionesSeleccionServicio(new AplicacionesSeleccionRepositorio() {
            @Override public List<AplicacionElegible> listar(int idPrograma) { return datos; }
            @Override public List<InsumoDeAplicacion> insumos(int id) { return List.of(); }
        });
    }

    @Test
    void sugiereLaElegibleMasCercanaYEnEmpateLaQueViene() throws Exception {
        ConsultaAplicaciones q = servicio().consultar(PedidoAplicacion.delPrograma(9), HOY);
        assertEquals(3, q.sugerida());     // 4 y 3 están a 7 días: gana la que viene
        q = servicio().consultar(new PedidoAplicacion(9, Set.of(3)), HOY);
        assertEquals(4, q.sugerida());     // 3 ya agregada
    }

    @Test
    void etiquetasYElegibles() throws Exception {
        ConsultaAplicaciones q = servicio().consultar(new PedidoAplicacion(9, Set.of(5)), HOY);
        assertFalse(q.elegible(datos.get(1)));
        assertEquals("sin insumos", q.etiqueta(datos.get(1)));
        assertEquals("1 insumo sin precio", q.etiqueta(datos.get(2)));
        assertTrue(q.elegible(datos.get(2)));
        assertEquals("ya agregada", q.etiqueta(datos.get(4)));
        assertFalse(q.elegible(datos.get(4)));
        assertNull(q.etiqueta(datos.get(0)));
    }

    @Test
    void etapaParaMostrarEImporte() {
        assertEquals("Vegetativo temprano",
                new AplicacionElegible(1, "", HOY, "VEGETATIVO_TEMPRANO", 1, 0, 0).etapaTexto());
        assertEquals("", new AplicacionElegible(1, "", HOY, null, 1, 0, 0).etapaTexto());
        assertEquals(25.0, new InsumoDeAplicacion(1, "X", 2.5, "kg", 10.0).importe(), 1e-9);
        assertEquals(0.0, new InsumoDeAplicacion(1, "X", 2.5, "kg", null).importe(), 1e-9);
    }
}
