package mx.sicra.core.insumos;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import mx.sicra.core.servicio.ErrorNegocio;
import org.junit.jupiter.api.Test;

/** Reglas de {@link InsumosSeleccionServicio}. */
class InsumosSeleccionServicioTest {

    final InsumoElegible urea = new InsumoElegible(1, "UREA", "NUTRIENTE", "X", 10, "kg", 5, 12.5);
    final InsumoElegible nuevo = new InsumoElegible(2, "PRODUCTO NUEVO", "FUNGICIDA", "", 0, "", null, null);
    final InsumoElegible diesel = new InsumoElegible(3, "DIESEL", "COMBUSTIBLES", "", 0, "L", 7, 25.0);

    @Test
    void categoriasDesdeElFiltroDeSwing() {
        assertEquals(List.of(), InsumosSeleccionServicio.categorias(""));
        assertEquals(List.of(), InsumosSeleccionServicio.categorias(null));
        assertEquals(List.of("COMBUSTIBLES", "ACEITES Y REFACCIONES", "SERVICIOS"),
                InsumosSeleccionServicio.categorias("'COMBUSTIBLES', 'ACEITES Y REFACCIONES','SERVICIOS','COMBUSTIBLES'"));
    }

    @Test
    void categoriasPresentesOrdenadas() {
        assertEquals(List.of("COMBUSTIBLES", "FUNGICIDA", "NUTRIENTE"),
                InsumosSeleccionServicio.categoriasPresentes(List.of(urea, nuevo, diesel, urea)));
    }

    @Test
    void inventariables() {
        assertTrue(InsumosSeleccionServicio.inventariable("NUTRIENTE"));
        assertFalse(InsumosSeleccionServicio.inventariable("MANO DE OBRA"));
        assertFalse(InsumosSeleccionServicio.inventariable("servicios"));
        assertFalse(InsumosSeleccionServicio.inventariable("MAQUILAS"));
    }

    @Test
    void sinPrecioSoloDondeNoSeGuardaCosto() {
        assertFalse(InsumosSeleccionServicio.elegible(nuevo, true));
        assertTrue(InsumosSeleccionServicio.elegible(nuevo, false));
        assertEquals(List.of(urea), InsumosSeleccionServicio.seleccion(List.of(urea, nuevo, urea), true));
        assertEquals(List.of(urea, nuevo), InsumosSeleccionServicio.seleccion(List.of(urea, nuevo), false));
        assertEquals("Marque al menos un insumo.", assertThrows(ErrorNegocio.class,
                () -> InsumosSeleccionServicio.seleccion(List.of(nuevo), true)).getMessage());
        assertEquals("Marque al menos un insumo.", assertThrows(ErrorNegocio.class,
                () -> InsumosSeleccionServicio.seleccion(List.of(), false)).getMessage());
    }
}
