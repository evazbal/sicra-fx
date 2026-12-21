package mx.sicra.core.campo;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.LocalDate;
import java.util.List;
import mx.sicra.core.nutricion.CalculadoraAplicacion;
import mx.sicra.core.nutricion.Elementos;
import org.junit.jupiter.api.Test;

class AplicadoCampoServicioTest {

    private static CalculadoraAplicacion.AporteFechado renglon(String fecha, double n) {
        return new CalculadoraAplicacion.AporteFechado(LocalDate.parse(fecha), new CalculadoraAplicacion.AporteRenglon(
                new Elementos(n, 0, 0, 0, 0, 0, 0.001, 0, 0, 0, 0, 0, 0, 0, 0, 0), 10));
    }

    private static final AplicadoCampoRepositorio FALSO = new AplicadoCampoRepositorio() {
        @Override
        public List<CalculadoraAplicacion.AporteFechado> aportesFechadosLote(int idLote) {
            return List.of(renglon("2026-03-01", 10), renglon("2026-03-01", 5), renglon("2026-04-01", 2.5));
        }

        @Override
        public List<CalculadoraAplicacion.AporteFechado> aportesFechadosMelga(int idMelga) {
            return List.of(renglon("2026-03-01", 1));
        }

        @Override
        public List<DosisFechada> dosisPorFechaLote(int idLote) {
            return List.of(new DosisFechada(LocalDate.parse("2026-03-01"), 0.1),
                    new DosisFechada(LocalDate.parse("2026-04-01"), 0.2));
        }

        @Override
        public BaseCampo baseLote(int idLote) {
            return new BaseCampo(35000, 1);
        }

        @Override
        public BaseCampo baseMelga(int idMelga) {
            return new BaseCampo(0, 0);
        }
    };

    @Test
    void acumuladoDelLoteUnPuntoPorFechaYTerminaEnElTotal() throws Exception {
        var puntos = new AplicadoCampoServicio(FALSO).acumuladoLote(1);
        assertEquals(2, puntos.size());
        assertEquals(15.0, puntos.get(0).acumulado().aporte().n(), 0.0);
        assertEquals(17.5, puntos.get(1).acumulado().aporte().n(), 0.0);
        assertEquals(3.0, puntos.get(1).acumulado().aporte().zn(), 0.0);   // micros en g, como el programa
        assertEquals(30.0, puntos.get(1).acumulado().costo(), 0.0);
    }

    @Test
    void insumosAcumuladosSumanSinErrorDeFlotante() throws Exception {
        var l = new AplicadoCampoServicio(FALSO).insumosAcumuladosLote(1);
        assertEquals(0.3, l.get(1).cantidad(), 0.0);
    }
}
