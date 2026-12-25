package mx.sicra.core.salud;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.util.List;
import mx.sicra.core.salud.Hallazgo.Destino;
import mx.sicra.core.salud.Hallazgo.Severidad;
import org.junit.jupiter.api.Test;

class ReglasSaludTest {

    @Test
    void densidadDentroDeLaTolerancia() {
        assertNull(ReglasSalud.densidad(60000, 50000));   // +20 %
        assertNull(ReglasSalud.densidad(67500, 50000));   // +35 % justo
        assertNull(ReglasSalud.densidad(32500, 50000));   // -35 % justo
    }

    @Test
    void densidadFueraDeTolerancia() {
        assertEquals(Severidad.INFO, ReglasSalud.densidad(70000, 50000));    // +40 %
        assertEquals(Severidad.INFO, ReglasSalud.densidad(30000, 50000));    // -40 %
        assertEquals(Severidad.CRITICO, ReglasSalud.densidad(100000, 50000)); // el doble
        assertEquals(Severidad.CRITICO, ReglasSalud.densidad(25000, 50000));  // la mitad
        assertNull(ReglasSalud.densidad(100000, 0));                          // sin referencia
    }

    @Test
    void superficieDelLoteContraSusMelgas() {
        assertNull(ReglasSalud.superficie(10.15, 10));                     // +1.5 %
        assertNull(ReglasSalud.superficie(9.85, 10));                      // -1.5 %
        assertEquals(Severidad.CRITICO, ReglasSalud.superficie(10.5, 10)); // melgas más que el lote
        assertEquals(Severidad.INFO, ReglasSalud.superficie(9, 10));       // superficie bruta
        assertNull(ReglasSalud.superficie(5, 0));
    }

    @Test
    void pronosticoViejo() {
        LocalDate hoy = LocalDate.of(2026, 12, 24);
        assertTrue(ReglasSalud.pronosticoViejo(null, hoy));
        assertFalse(ReglasSalud.pronosticoViejo(hoy, hoy));
        assertFalse(ReglasSalud.pronosticoViejo(hoy.minusDays(2), hoy));
        assertTrue(ReglasSalud.pronosticoViejo(hoy.minusDays(3), hoy));
    }

    @Test
    void preciosRepetidos() {
        assertEquals(Severidad.CRITICO, ReglasSalud.preciosRepetidos(false, true));
        assertEquals(Severidad.AVISO, ReglasSalud.preciosRepetidos(true, true));
        assertEquals(Severidad.AVISO, ReglasSalud.preciosRepetidos(false, false));
    }

    @Test
    void medianaParEImpar() {
        assertEquals(3, ReglasSalud.mediana(new double[]{5, 1, 3}), 1e-9);
        assertEquals(2.5, ReglasSalud.mediana(new double[]{4, 1, 3, 2}), 1e-9);
    }

    @Test
    void textos() {
        assertEquals("$1.00", ReglasSalud.listaY(List.of("$1.00")));
        assertEquals("a, b y c", ReglasSalud.listaY(List.of("a", "b", "c")));
        assertEquals("A, B, C y 2 más", ReglasSalud.primeros(List.of("A", "B", "C", "D", "E")));
        assertEquals("A, B", ReglasSalud.primeros(List.of("A", "B")));
    }

    @Test
    void hallazgoConservaSusIds() {
        Hallazgo h = new Hallazgo(Severidad.AVISO, "Lotes y melgas", "L2", "Lote X · melga 1", "…", Destino.MELGA)
                .melga(3, 7, 11);
        assertEquals(3, h.idPredio());
        assertEquals(7, h.idLote());
        assertEquals(11, h.idMelga());
        assertTrue(h.corregible());
        Hallazgo i = new Hallazgo(Severidad.CRITICO, "Insumos", "I2", "UREA", "…", Destino.INSUMO).insumo(5, "UREA");
        assertEquals("UREA", i.nombre());
        assertEquals(0, i.idLote());
        assertEquals(11, h.idRegistro());
        assertEquals("melga", h.tipoRegistro());
        assertEquals(5, i.idRegistro());
        Hallazgo a = new Hallazgo(Severidad.AVISO, "Capturas de campo", "C2", "x", "…", Destino.ACTIVIDAD)
                .actividad(1, 2, 3, 8113);
        assertEquals(8113, a.idRegistro());
        Hallazgo n = new Hallazgo(Severidad.AVISO, "Clima y georreferencia", "G5", "Pronóstico", "…", Destino.NINGUNO);
        assertEquals(0, n.idRegistro());
        assertEquals("", n.tipoRegistro());
    }

    @Test
    void claveFijaIgnorableYHuella() {
        Hallazgo a = new Hallazgo(Severidad.AVISO, "Lotes y melgas", "L2", "Lote X · melga 1", "Sin siembra",
                Destino.MELGA).melga(3, 7, 422).variante("siembra");
        Hallazgo b = new Hallazgo(Severidad.AVISO, "Lotes y melgas", "L2", "Lote X · melga 1", "Sin plantas",
                Destino.MELGA).melga(3, 7, 422).variante("plantas");
        assertEquals("L2|MELGA|422|siembra", a.clave());
        assertNotEquals(a.clave(), b.clave());
        assertTrue(a.ignorable());
        assertEquals(64, a.huella().length());
        // la huella sigue a la descripción: el mismo dato da la misma huella; si cambia, otra
        Hallazgo a2 = new Hallazgo(Severidad.AVISO, "Lotes y melgas", "L2", "otro texto", "Sin siembra",
                Destino.MELGA).melga(3, 7, 422).variante("siembra");
        assertEquals(a.huella(), a2.huella());
        assertNotEquals(a.huella(), b.huella());
        // sin registro (pronóstico viejo, revisión que falló): no se ignora
        assertFalse(new Hallazgo(Severidad.AVISO, "Clima y georreferencia", "G5", "Pronóstico", "Viejo",
                Destino.NINGUNO).ignorable());
    }

    @Test
    void revisionSeparaLoIgnoradoYLoQueReaparecio() {
        Hallazgo h1 = new Hallazgo(Severidad.CRITICO, "Insumos", "I2", "UREA", "Sin composición", Destino.INSUMO)
                .insumo(5, "UREA");
        Hallazgo h2 = new Hallazgo(Severidad.INFO, "Lotes y melgas", "L3", "Lote X · melga 1",
                "Densidad de 70,000", Destino.MELGA).melga(1, 2, 3);
        Hallazgo h3 = new Hallazgo(Severidad.AVISO, "Lotes y melgas", "L2", "Lote X · melga 2", "Sin siembra",
                Destino.MELGA).melga(1, 2, 4).variante("siembra");
        var ign = new java.util.HashMap<String, SaludDatosServicio.Ignorado>();
        ign.put(h1.clave(), new SaludDatosServicio.Ignorado(h1.clave(), h1.huella(), "I2", "UREA", "Es urea pura", 1,
                "admin", null));
        // h2 se ignoró cuando la densidad era otra: reaparece
        ign.put(h2.clave(), new SaludDatosServicio.Ignorado(h2.clave(), "x".repeat(64), "L3", "", "Semillero", 1,
                "admin", null));
        var r = new SaludDatosServicio.Revision(List.of(h1, h2, h3), ign);
        assertTrue(r.ignorado(h1));
        assertFalse(r.ignorado(h2));
        assertTrue(r.reaparecio(h2));
        assertFalse(r.ignorado(h3));
        assertEquals(List.of(h2, h3), r.activos());
        assertEquals(1, r.cuantosIgnorados());
    }

    @Test
    void resumenPorGravedadYArea() {
        var r = SaludDatosServicio.resumen(List.of(
                new Hallazgo(Severidad.CRITICO, "Insumos", "I2", "a", "", Destino.INSUMO),
                new Hallazgo(Severidad.AVISO, "Lotes y melgas", "L2", "b", "", Destino.MELGA),
                new Hallazgo(Severidad.INFO, "Insumos", "I3", "c", "", Destino.INSUMO)));
        assertEquals(1, r.criticos());
        assertEquals(1, r.avisos());
        assertEquals(1, r.info());
        assertEquals(3, r.total());
        assertEquals(2, r.porArea().get("Insumos"));
        assertEquals(List.of("Insumos", "Lotes y melgas"), List.copyOf(r.porArea().keySet()));
    }
}
