package mx.sicra.core.insumos.catalogo;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.List;
import mx.sicra.core.servicio.ErrorNegocio;
import org.junit.jupiter.api.Test;

class CalculadoraMezclaTest {

    private static Nutrientes n(double nn, double k, double no3, double nh4) {
        double[] v = new double[22];
        v[0] = nn;
        v[2] = k;
        v[16] = no3;
        v[17] = nh4;
        return Nutrientes.de(v);
    }

    @Test
    void masaPorUnidad() {
        assertEquals(2.0, CalculadoraMezcla.masaKg(2, "KG", 0, "x"));
        assertEquals(0.5, CalculadoraMezcla.masaKg(500, "g", 0, "x"));
        assertEquals(1000.0, CalculadoraMezcla.masaKg(1, "TON", 0, "x"));
        assertEquals(2.6, CalculadoraMezcla.masaKg(2, "L", 1.3, "x"), 1e-9);
        assertEquals(0.65, CalculadoraMezcla.masaKg(500, "ML", 1.3, "x"), 1e-9);
        var e = assertThrows(ErrorNegocio.class, () -> CalculadoraMezcla.masaKg(1, "L", 0, "ÁCIDO"));
        assertTrue(e.getMessage().contains("ÁCIDO") && e.getMessage().contains("densidad"));
        assertThrows(ErrorNegocio.class, () -> CalculadoraMezcla.masaKg(1, "PZA", 1, "x"));
        assertThrows(ErrorNegocio.class, () -> CalculadoraMezcla.masaKg(1, null, 1, "x"));
        assertThrows(ErrorNegocio.class, () -> CalculadoraMezcla.derivar(List.of()));
    }

    @Test
    void composicionFormasDeNIngredientesYCosto() {
        // 1 kg de nitrato (N 15, NO3 100 %, $20/kg) + 3 kg de sulfato de potasio (K₂O 50, $10/kg).
        var nitrato = new CalculadoraMezcla.Componente(1, "NITRATO", 1, "KG", 0, n(15, 0, 100, 0),
                List.of(new ContenidoIA(7, "AUXINA", new BigDecimal("1"), UnidadIA.PORCENTAJE)), 20);
        // 2 L de un líquido de densidad 1.25 (2.5 kg) con N 8 (50 % NH4), auxina 5 g/L, $4/L.
        var liquido = new CalculadoraMezcla.Componente(2, "LIQUIDO", 2, "L", 1.25, n(8, 0, 0, 50),
                List.of(new ContenidoIA(7, "AUXINA", new BigDecimal("5"), UnidadIA.G_L)), 4);
        var sulfato = new CalculadoraMezcla.Componente(3, "SULFATO K", 3, "KG", 0, n(0, 50, 0, 0), List.of(), 10);
        ResultadoMezcla r = CalculadoraMezcla.derivar(List.of(nitrato, liquido, sulfato));

        double masa = 1 + 2.5 + 3;
        assertEquals(masa, r.masaTotalKg(), 1e-9);
        assertEquals((float) ((15 * 1 + 8 * 2.5) / masa), r.nutrientes().n(), 1e-6);
        assertEquals((float) (50 * 3 / masa), r.nutrientes().k(), 1e-6);
        // Formas de N por masa de N: NO3 = 15/(15+20) ; NH4 = 0.5·20/(15+20)
        assertEquals((float) (100.0 * 15 / 35), r.nutrientes().nNo3(), 1e-4);
        assertEquals((float) (50.0 * 20 / 35), r.nutrientes().nNh4(), 1e-4);
        // Auxina: 1 % = 10 000 ppm en 1 kg; 5 g/L ÷ 1.25 = 4 000 ppm en 2.5 kg.
        assertEquals(1, r.ingredientes().size());
        assertEquals(UnidadIA.PPM, r.ingredientes().get(0).unidad());
        assertEquals((10_000 * 1 + 4_000 * 2.5) / masa, r.ingredientes().get(0).concentracion().doubleValue(), 1e-3);
        assertEquals((20 + 4 * 2 + 10 * 3) / masa, r.precioPorKg(), 1e-9);
    }
}
