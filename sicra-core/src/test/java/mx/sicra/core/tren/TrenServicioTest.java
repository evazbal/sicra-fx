package mx.sicra.core.tren;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import mx.sicra.core.datos.PoolConexiones;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Solo lectura contra el servidor de prueba: coherencia del Tren sobre las melgas reales. */
class TrenServicioTest {

    TrenServicio servicio;

    @BeforeEach
    void abrir() {
        String host = System.getProperty("sicra.prueba.host");
        assumeTrue(host != null && !host.isBlank(), "sin -Dsicra.prueba.host: se omite la prueba con servidor");
        PoolConexiones.asegurar(host);
        servicio = new TrenServicio();
    }

    @Test
    void melgasUbicadasConDiasDeSuUnidad() throws Exception {
        LocalDate hoy = LocalDate.of(2026, 12, 24);
        List<MelgaTren> todas = servicio.porMelgas(ids(), hoy);
        assumeTrue(!todas.isEmpty(), "sin melgas activas");
        for (MelgaTren m : todas) {
            if (m.cosechada()) {
                assertEquals(MelgaTren.COSECHADA, m.etapa());
                assertFalse(m.excede());
                continue;
            }
            if (m.etapa() == null) {
                continue;
            }
            LocalDate desde = m.unidad() == UnidadTiempo.DDI ? m.induccion() : m.siembra();
            assertNotNull(desde, "melga " + m.idMelga());
            assertEquals(ChronoUnit.DAYS.between(desde, hoy), m.dias(), "melga " + m.idMelga());
            if (m.induccion() != null && m.usaInduccionFloral()) {
                assertEquals(UnidadTiempo.DDI, m.unidad(), "melga inducida " + m.idMelga());
            }
        }
        // el conteo del tablero es el de las melgas con alerta a hoy
        int idEmpresa = todas.get(0).idEmpresa();
        long conAlerta = servicio.porEmpresa(idEmpresa, null).stream().filter(MelgaTren::excede).count();
        assertEquals(conAlerta, servicio.conteoAtencion(idEmpresa));
        // la unión de estaciones no repite claves
        List<Estacion> est = servicio.estacionesUnion(todas);
        assertEquals(est.size(), est.stream().map(Estacion::clave).distinct().count());
        assertTrue(servicio.porMelgas(List.of(), hoy).isEmpty());
    }

    private List<Integer> ids() throws Exception {
        try (var c = PoolConexiones.obtenerConexion();
                var rs = c.createStatement().executeQuery("SELECT idMelga FROM v_tren_melga")) {
            List<Integer> l = new java.util.ArrayList<>();
            while (rs.next()) {
                l.add(rs.getInt(1));
            }
            return l;
        }
    }
}
