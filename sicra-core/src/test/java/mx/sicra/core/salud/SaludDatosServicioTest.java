package mx.sicra.core.salud;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.List;
import mx.sicra.core.datos.PoolConexiones;
import mx.sicra.core.salud.Hallazgo.Destino;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Solo lectura contra el servidor de prueba: las revisiones corren y cada hallazgo sabe a dónde llevar. */
class SaludDatosServicioTest {

    SaludDatosServicio servicio;

    @BeforeEach
    void abrir() {
        String host = System.getProperty("sicra.prueba.host");
        assumeTrue(host != null && !host.isBlank(), "sin -Dsicra.prueba.host: se omite la prueba con servidor");
        PoolConexiones.asegurar(host);
        servicio = new SaludDatosServicio();
    }

    @Test
    void todasLasRevisionesCorrenYLosHallazgosLlevanASuRegistro() throws Exception {
        int empresa = empresaConLotes();
        assumeTrue(empresa > 0, "sin empresa con lotes");
        List<Hallazgo> l = servicio.revisar(empresa);
        for (Hallazgo h : l) {
            assertNotEquals("ERR", h.regla(), "falló una revisión: " + h.registro() + " — " + h.descripcion());
            assertNotNull(h.descripcion());
            switch (h.destino()) {
                case LOTE -> assertTrue(h.idLote() > 0 && h.idPredio() > 0, h.registro());
                case MELGA -> assertTrue(h.idMelga() > 0 && h.idLote() > 0, h.registro());
                case ACTIVIDAD -> assertTrue(h.idActividadMelga() > 0 && h.idMelga() > 0, h.registro());
                case INSUMO, PRECIO -> assertTrue(h.idInsumo() > 0, h.registro());
                case APLICACION -> assertTrue(h.idAplicacion() > 0, h.registro());
                case GASTO -> assertTrue(h.idGasto() > 0, h.registro());
                case ESTACION -> assertTrue(h.idEstacion() > 0, h.registro());
                case NINGUNO -> assertEquals(Destino.NINGUNO, h.destino());
            }
        }
        // críticos primero
        for (int i = 1; i < l.size(); i++) {
            assertTrue(l.get(i - 1).severidad().compareTo(l.get(i).severidad()) <= 0);
        }
        assertEquals(l.size(), SaludDatosServicio.resumen(l).total());
    }

    private static int empresaConLotes() throws Exception {
        try (Connection c = PoolConexiones.obtenerConexion();
             PreparedStatement ps = c.prepareStatement("SELECT p.idEmpresa FROM lotes l JOIN predios p "
                     + "ON p.idPredio = l.idPredio GROUP BY p.idEmpresa ORDER BY COUNT(*) DESC LIMIT 1");
             ResultSet rs = ps.executeQuery()) {
            return rs.next() ? rs.getInt(1) : 0;
        }
    }
}
