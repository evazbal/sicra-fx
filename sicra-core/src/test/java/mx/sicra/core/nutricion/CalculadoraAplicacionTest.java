package mx.sicra.core.nutricion;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;

class CalculadoraAplicacionTest {

    /** Composición con N, P₂O₅, K₂O, CaO y Zn; lo demás en 0. */
    static Composicion comp(float n, float p2o5, float k2o, float cao, float zn) {
        return new Composicion(n, p2o5, k2o, cao, 0, 0, zn, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0);
    }

    static final RangosBalance ZONA = new RangosBalance(0.8f, 1.2f, 0.1f, 0.3f, 0.2f, 0.6f, 0.1f, 0.3f, 0.1f, 0.3f);

    @Test
    void fraccionesPasanOxidoAElementoYSoloNutrientes() {
        Elementos e = Elementos.fracciones(comp(13, 0, 46, 0, 0), true, 0, 0, 0);
        assertEquals(0.13f, e.n(), 1e-6);
        assertEquals(46 * 0.8302f / 100, e.k(), 1e-6);
        // Un no nutriente solo conserva lo declarado como ingrediente activo (húmicos/fúlvicos/silicio).
        Elementos o = Elementos.fracciones(comp(13, 0, 46, 0, 0), false, 0.12f, 0.05f, 0.02f);
        assertEquals(0f, o.n());
        assertEquals(0f, o.k());
        assertEquals(0.12f, o.hum());
        assertEquals(0.05f, o.ful());
        assertEquals(0.02f, o.si());
        assertEquals(Elementos.CERO, Elementos.fracciones(null, true, 0, 0, 0));
    }

    @Test
    void totalesDeUnaAplicacion() {
        var kno3 = new InsumoAplicado("NUTRIENTE", 10, 25, Elementos.fracciones(comp(13, 0, 46, 0, 0), true, 0, 0, 0));
        var zinc = new InsumoAplicado("NUTRIENTE", 2, 80, Elementos.fracciones(comp(0, 0, 0, 0, 14), true, 0, 0, 0));
        var adherente = new InsumoAplicado("COADYUVANTE", 0.5f, 120, Elementos.CERO);
        TotalesAplicacion t = CalculadoraAplicacion.totales(List.of(kno3, zinc, adherente), 1000);
        assertEquals(1.3f, t.aporte().n(), 1e-5);                 // kg
        assertEquals(10 * 0.46f * 0.8302f, t.aporte().k(), 1e-4);
        assertEquals(280f, t.aporte().zn(), 1e-3);                // g (×1000)
        assertEquals(250 + 160 + 60, t.costo(), 1e-3);
        assertEquals(12.5f, t.unidadesInsumos(), 1e-6);           // CaT: todos los insumos
        assertEquals(12f, t.cantidadNutriente(), 1e-6);           // solo NUTRIENTE
        assertEquals(1.2f, t.sat(), 1e-5);                        // 12 kg en 1000 L = 1.2 %
        assertEquals(1300f, t.ppmN(), 1e-2);                      // mg/L
        // Sin agua no hay SAT ni ppm.
        TotalesAplicacion s = CalculadoraAplicacion.totales(List.of(kno3), 0);
        assertEquals(0f, s.sat());
        assertEquals(0f, s.ppmN());
        assertEquals(1.3f, s.aporte().n(), 1e-5);
    }

    @Test
    void totalesDelProgramaPasanMicrosAGramos() {
        var a = new CalculadoraAplicacion.AporteRenglon(new Elementos(1, 0.5f, 2, 0, 0, 0, 0.01f, 0, 0, 0, 0, 0, 0, 0, 0,
                0), 100);
        var b = new CalculadoraAplicacion.AporteRenglon(new Elementos(3, 0, 1, 0, 0, 0, 0.02f, 0, 0, 0, 0, 0, 0, 0, 0,
                0), 50);
        TotalesPrograma t = CalculadoraAplicacion.totalesPrograma(List.of(a, b));
        assertEquals(4f, t.aporte().n());
        assertEquals(3f, t.aporte().k());
        assertEquals(30f, t.aporte().zn(), 1e-3);
        assertEquals(150f, t.costo());
    }

    @Test
    void semaforoContraLaBanda() {
        Semaforo s = CalculadoraAplicacion.semaforo(1.0f, 0.05f, 1.0f, 0.6f, 0, 0.2f, ZONA, true);
        assertEquals(new Semaforo.Celda(Semaforo.Color.VERDE, "1.00"), s.k());
        assertEquals(Semaforo.Color.VERDE, s.n().color());            // 1.00 dentro de 0.8–1.2
        assertEquals(new Semaforo.Celda(Semaforo.Color.AMARILLO, "0.05"), s.p()); // debajo del mínimo
        assertEquals(Semaforo.Color.ROJO, s.ca().color());            // en el máximo = rojo
        assertEquals(new Semaforo.Celda(Semaforo.Color.AMARILLO, "0.00"), s.mg()); // sin Mg
        // Sin K: el nutriente presente queda «>>K» en rojo; K amarillo.
        Semaforo sinK = CalculadoraAplicacion.semaforo(1, 0, 0, 0, 0, 0, ZONA, true);
        assertEquals(new Semaforo.Celda(Semaforo.Color.AMARILLO, "0.00"), sinK.k());
        assertEquals(new Semaforo.Celda(Semaforo.Color.ROJO, ">>K"), sinK.n());
    }

    @Test
    void laAplicacionRedondeaAntesDeCompararYElProgramaNo() {
        // N/K = 1.196: la aplicación lo redondea a 1.20 (= máximo → rojo); el programa compara 1.196 (verde).
        var t = new TotalesAplicacion(new Elementos(1.196f, 0, 1, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0), 0, 0, 0, 0, 0,
                0, 0, 0, 0, 0);
        assertEquals(Semaforo.Color.ROJO, CalculadoraAplicacion.semaforoAplicacion(t, ZONA).n().color());
        var p = new TotalesPrograma(t.aporte(), 0);
        assertEquals(Semaforo.Color.VERDE, CalculadoraAplicacion.semaforoPrograma(p, ZONA).n().color());
        assertEquals("1.20", CalculadoraAplicacion.semaforoPrograma(p, ZONA).n().texto());
    }
}
