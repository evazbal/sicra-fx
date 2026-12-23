package mx.sicra.core.lotes;

import static org.junit.jupiter.api.Assertions.*;

import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class ReglasLotesTest {

    @Test
    void validaciones() {
        assertEquals(ReglasLotes.ValidacionPredio.OK, ReglasLotes.validarPredio("A", "Mpio", 10, "Yo", "RENTADO"));
        assertEquals(ReglasLotes.ValidacionPredio.SIN_NOMBRE, ReglasLotes.validarPredio(" ", "M", 10, "Yo", "PROPIO"));
        assertEquals(ReglasLotes.ValidacionPredio.SUPERFICIE_INVALIDA, ReglasLotes.validarPredio("A", "M", 0, "Yo", "PROPIO"));
        assertEquals(ReglasLotes.ValidacionPredio.SIN_TENENCIA, ReglasLotes.validarPredio("A", "M", 1, "Yo", null));
        assertEquals(ReglasLotes.ValidacionLote.SIN_PROGRAMA, ReglasLotes.validarLote("L", "", 1, true, true));
        assertEquals(ReglasLotes.ValidacionLote.CICLO_INVALIDO, ReglasLotes.validarLote("L", "P", 1, false, true));
        assertEquals(ReglasLotes.ValidacionMelga.SIN_NOPLANTAS,
                ReglasLotes.validarMelga("M1", 0, 1, "Hijuelo", "MD2", true, true));
        assertEquals(ReglasLotes.ValidacionMelga.OK, ReglasLotes.validarMelga("M1", 5, 1, "", "Maíz", true, false));
        assertEquals(ReglasLotes.ValidacionMelga.SIN_TIPOPLANTA,
                ReglasLotes.validarMelga("M1", 5, 1, "", "MD2", true, true));
        assertEquals("Seleccione una fecha Válida", ReglasLotes.ValidacionMelga.SIN_FECHA.mensaje());
    }

    @Test
    void superficieYDensidad() {
        assertTrue(ReglasLotes.cabe(10.1f, 0, 5.2f, 15.3f), "el ruido de los float no rechaza");
        assertFalse(ReglasLotes.cabe(10, 0, 5.01, 15));
        assertTrue(ReglasLotes.cabe(15, 5, 5, 15), "al cambiar, lo anterior se descuenta");
        assertEquals(60000, ReglasLotes.densidad(120000, 2), 1e-9);
        assertEquals(0, ReglasLotes.densidad(100, 0));
        assertEquals(165000, ReglasLotes.plantasImplicitas(55000, 3));
    }

    @Test
    void objetivosConInduccion() {
        LocalDate ind = LocalDate.of(2027, 3, 1);
        ReglasLotes.ObjetivoLote o = ReglasLotes.objetivoLote(true, ind, 240, 170);
        assertEquals(ind, o.induccion());
        assertEquals(ind.plusDays(170), o.cosecha());
        assertEquals(410, o.cicloCosechaDias());
        Lote l = new Lote(1, 1, 1, "P", "", 1, "C", "L", 1, true, null, o.cosecha(), o.cicloCosechaDias(), null,
                null, null, 1, null, null, null, null);
        ReglasLotes.ObjetivoCaptura c = ReglasLotes.objetivoParaCaptura(true, l, 170);
        assertEquals(ind, c.fecha(), "lote viejo sin inducción: se deduce = cosecha − DDTIF");
        assertEquals(240, c.cicloDias());
        ReglasLotes.ObjetivoLote sin = ReglasLotes.objetivoLote(false, ind, 120, 170);
        assertNull(sin.induccion());
        assertEquals(ind, sin.cosecha());
        assertEquals(ind.plusDays(170), ReglasLotes.objetivoMelga(true, ind, 170).cosecha());
        assertNull(ReglasLotes.cicloCapturado("-3"));
        assertEquals(90, ReglasLotes.cicloCapturado(" 90 "));
    }

    @Test
    void resumenDelLote() {
        Melga a = new Melga(1, "A", 1, 0, "", 1, "V", 1.5, 90000, LocalDate.now(), false, false, null, null, null,
                null, null);
        Melga b = new Melga(2, "B", 1, 0, "", 1, "V", 0.5, 30000, LocalDate.now(), false, false, null, null, null,
                null, null);
        ReglasLotes.ResumenLote r = ReglasLotes.resumen(List.of(a, b), 1, 2, 0);
        assertEquals(120000, r.noPlantas());
        assertEquals(60000, r.densidad(), 1e-9);
        ReglasLotes.ResumenLote p = ReglasLotes.resumen(List.of(), 7, 4, 25000);
        assertTrue(p.delPrograma());
        assertEquals(100000, p.noPlantas());
        assertFalse(ReglasLotes.resumen(List.of(), ReglasLotes.ID_CULTIVO_PINA, 4, 25000).delPrograma(),
                "piña nunca estima con el programa");
    }

    @Test
    void plazoDeLaRenta() {
        LocalDate hoy = LocalDate.of(2026, 12, 23);
        assertEquals("Vence hoy", ReglasLotes.plazoRenta(hoy, hoy).texto());
        assertEquals("Vence en 1 día", ReglasLotes.plazoRenta(hoy.plusDays(1), hoy).texto());
        assertEquals("Vence en 1,104 días", ReglasLotes.plazoRenta(LocalDate.of(2029, 12, 31), hoy).texto());
        ReglasLotes.PlazoRenta v = ReglasLotes.plazoRenta(LocalDate.of(2026, 12, 18), hoy);
        assertTrue(v.vencido());
        assertEquals("Venció hace 5 días", v.texto());
    }

    @Test
    void georreferencia() {
        assertEquals("14°15'26.25\"", Georreferencia.aDMS(14.2572917));
        assertEquals(-89.5, Georreferencia.parse("89°30'W"), 1e-9);
        assertEquals(14.2572917, Georreferencia.parse("14.2572917"), 1e-12);
        assertEquals(-14.2572917, Georreferencia.leer("14.2572917", "S", true), 1e-12);
        assertEquals("W", Georreferencia.hemisferioDelTexto("-96.5", false));
        assertNull(Georreferencia.leer(" ", "N", true));
        assertThrows(IllegalArgumentException.class, () -> Georreferencia.leer("abc", "N", true));
        assertThrows(IllegalArgumentException.class, () -> Georreferencia.leer("95", "N", true));
    }

    @Test
    void cosechaProyectadaEnCascada() {
        LocalDate cm = LocalDate.of(2027, 3, 1), im = LocalDate.of(2026, 10, 1), sb = LocalDate.of(2026, 1, 10),
                il = LocalDate.of(2026, 11, 1), cl = LocalDate.of(2027, 6, 1);
        var r = ReglasLotes.cosechaProyectada(cm, im, sb, 400, il, cl, 170);
        assertEquals(cm, r.fecha());
        assertEquals(ReglasLotes.OrigenCosecha.MELGA, r.origen());
        r = ReglasLotes.cosechaProyectada(null, im, sb, 400, il, cl, 170);
        assertEquals(im.plusDays(170), r.fecha());
        assertEquals(ReglasLotes.OrigenCosecha.INDUCCION_MELGA, r.origen());
        r = ReglasLotes.cosechaProyectada(null, null, sb, 400, il, cl, 170);
        assertEquals(sb.plusDays(400), r.fecha());
        assertEquals(ReglasLotes.OrigenCosecha.CICLO_LOTE, r.origen());
        r = ReglasLotes.cosechaProyectada(null, null, null, 400, il, cl, 170);
        assertEquals(il.plusDays(170), r.fecha(), "sin siembra el ciclo no aplica");
        r = ReglasLotes.cosechaProyectada(null, null, sb, null, null, cl, 170);
        assertEquals(cl, r.fecha());
        assertEquals(ReglasLotes.OrigenCosecha.LOTE, r.origen());
        r = ReglasLotes.cosechaProyectada(null, null, sb, null, null, null, 170);
        assertNull(r.fecha());
        assertNull(r.origen());
        assertEquals(LocalDate.of(2027, 3, 20), ReglasLotes.cosechaDeInduccion(LocalDate.of(2026, 10, 1), 170));
        assertNull(ReglasLotes.cosechaDeInduccion(null, 170));
        assertEquals("COALESCE(m.FechaCosechaObjetivo, DATE_ADD(m.FechaInduccionObjetivo, INTERVAL 170 DAY), "
                + "DATE_ADD(m.fechaSiembra, INTERVAL l.CicloObjetivoDias DAY), "
                + "DATE_ADD(l.FechaInduccionObjetivo, INTERVAL 170 DAY), l.FechaCosechaObjetivo)",
                ReglasLotes.sqlCosechaProyectada("m", "l", 170));
    }
}
