package mx.sicra.core.auditoria;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.time.LocalDate;
import java.util.List;
import mx.sicra.core.datos.PoolConexiones;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Solo lectura contra el servidor de prueba: los filtros se respetan y el orden es del más reciente. */
class AuditoriaServicioTest {

    AuditoriaServicio servicio;

    @BeforeEach
    void abrir() {
        String host = System.getProperty("sicra.prueba.host");
        assumeTrue(host != null && !host.isBlank(), "sin -Dsicra.prueba.host: se omite la prueba con servidor");
        PoolConexiones.asegurar(host);
        servicio = new AuditoriaServicio();
    }

    @Test
    void sinFiltrosVieneDelMasRecienteYConTope() throws Exception {
        List<AuditoriaServicio.Movimiento> l = servicio.consultar(AuditoriaServicio.Filtro.TODO);
        assumeTrue(!l.isEmpty(), "bitácora vacía");
        assertTrue(l.size() <= AuditoriaServicio.LIMITE);
        for (int i = 1; i < l.size(); i++) {
            assertFalse(l.get(i).fechaHora().isAfter(l.get(i - 1).fechaHora()), "orden en " + i);
        }
        for (AuditoriaServicio.Movimiento m : l) {
            assertNotNull(m.usuario());
            assertNotNull(m.tipo(), "operación desconocida: " + m.operacion());
        }
    }

    @Test
    void losFiltrosSeRespetan() throws Exception {
        List<AuditoriaServicio.Movimiento> todo = servicio.consultar(AuditoriaServicio.Filtro.TODO);
        assumeTrue(!todo.isEmpty(), "bitácora vacía");
        AuditoriaServicio.Movimiento m = todo.get(0);
        LocalDate dia = m.fechaHora().toLocalDate();
        List<AuditoriaServicio.Movimiento> l = servicio.consultar(
                new AuditoriaServicio.Filtro(dia, dia, m.tabla(), m.tipo(), m.idUsuario() > 0 ? m.idUsuario() : null));
        assertTrue(l.stream().anyMatch(x -> x.id() == m.id()), "el mismo renglón aparece con sus filtros");
        for (AuditoriaServicio.Movimiento x : l) {
            assertEquals(dia, x.fechaHora().toLocalDate());
            assertEquals(m.tabla(), x.tabla());
            assertEquals(m.operacion(), x.operacion());
        }
        assertTrue(servicio.consultar(new AuditoriaServicio.Filtro(dia.plusDays(1), dia, null, null, null)).isEmpty(),
                "desde después de hasta: nada");
        assertFalse(servicio.usuarios().isEmpty());
    }
}
