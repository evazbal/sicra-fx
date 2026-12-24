package mx.sicra.core.cosecha;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.LocalDate;
import java.util.List;
import mx.sicra.core.servicio.ErrorNegocio;
import org.junit.jupiter.api.Test;

class CalculoCosechaTest {

    static Bloque bloque(int idMelga, double estibas, double alto, int tendido) {
        return new Bloque(0, idMelga, "M" + idMelga, 1, "L", 1, "P", 1, "GRANDE", estibas, alto, tendido, false);
    }

    static Embarque embarque(double peso, double precio) {
        return new Embarque(0, LocalDate.of(2026, 12, 1), peso, precio, Destino.NACIONAL, Transporte.TORTON, "ACME",
                "", "", "");
    }

    @Test
    void piezasImporteYPromedio() {
        assertEquals(10 * 6 * 25, CalculoCosecha.piezas(10, 6, 25), 1e-9);
        assertEquals(30_000, CalculoCosecha.importe(10_000, 3), 1e-9);
        assertEquals(1.5, CalculoCosecha.pesoPromedio(1500, 1000), 1e-9);
        assertEquals(0, CalculoCosecha.pesoPromedio(1500, 0), 1e-9);
    }

    @Test
    void repartoPorPiezasSumaElPesoDelEmbarque() {
        CapturaEmbarque c = new CapturaEmbarque(embarque(9000, 4),
                List.of(bloque(1, 10, 6, 25), bloque(2, 5, 6, 25), bloque(3, 3, 5, 20)));
        double suma = 0;
        for (int i = 0; i < c.bloques().size(); i++) {
            suma += c.kgDeBloque(i);
        }
        assertEquals(9000, suma, 1e-6);
        assertEquals(9000 * 1500 / c.piezas(), c.kgDeBloque(0), 1e-6);
        assertEquals(c.kgDeBloque(1) * 4, CalculoCosecha.importeDeBloque(9000, 4, 750, c.piezas()), 1e-6);
        assertEquals(0, CalculoCosecha.kgDeBloque(9000, 10, 0), 1e-9);
    }

    @Test
    void fragmentosSql() {
        assertEquals("(cd.NoEstibas * cd.AltoEstiba * cd.FrutaXTendido)", CalculoCosecha.piezasSql("cd"));
        assertEquals("(NoEstibas * AltoEstiba * FrutaXTendido)", CalculoCosecha.piezasSql(null));
    }

    @Test
    void reglas() {
        CapturaEmbarque ok = new CapturaEmbarque(embarque(9000, 4), List.of(bloque(1, 10, 6, 25)));
        ReglasCosecha.validar(ok);
        assertThrows(ErrorNegocio.class, () -> ReglasCosecha.validar(new CapturaEmbarque(embarque(0, 4),
                ok.bloques())));
        assertThrows(ErrorNegocio.class, () -> ReglasCosecha.validar(new CapturaEmbarque(embarque(9000, 4),
                List.of())));
        ErrorNegocio e = assertThrows(ErrorNegocio.class, () -> ReglasCosecha.validar(new CapturaEmbarque(
                embarque(9000, 4), List.of(bloque(1, 10, 6, 25), bloque(7, 10, 0, 25)))));
        assertEquals("Bloque 2 (melga M7): indique el alto de la estiba (tendidos).", e.getMessage());
    }

    @Test
    void mismoContenidoIgnoraIdsYNombres() {
        Bloque a = bloque(1, 10, 6, 25);
        Bloque b = new Bloque(99, 1, "otro", 5, "x", 5, "y", 1, "GRANDE", 10, 6, 25, false);
        assertEquals(true, a.mismoContenido(b));
        assertEquals(false, a.mismoContenido(bloque(1, 10, 6, 24)));
    }
}
