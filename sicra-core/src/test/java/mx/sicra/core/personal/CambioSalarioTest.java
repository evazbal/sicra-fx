package mx.sicra.core.personal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Optional;
import mx.sicra.core.personal.CambioSalario.Actual;
import org.junit.jupiter.api.Test;

class CambioSalarioTest {

    final Salario jornal = new Salario(10, "JORNAL", 100, 250);
    final Salario cinco = new Salario(11, "JORNADA 5 HORAS", 101, 260);
    final List<Salario> catalogo = List.of(jornal, cinco);

    @Test
    void comunSoloSiTodasIguales() {
        assertEquals(Optional.of(10), CambioSalario.comun(List.of(new Actual(10, 250), new Actual(10, 240))));
        assertEquals(Optional.empty(), CambioSalario.comun(List.of(new Actual(10, 250), new Actual(11, 260))));
        assertEquals(Optional.empty(), CambioSalario.comun(List.of()));
        assertEquals(Optional.empty(), CambioSalario.comun(List.of(new Actual(0, 0))));
    }

    @Test
    void sinCambioSiMismoTipoYTarifa() {
        assertTrue(CambioSalario.sinCambio(List.of(new Actual(11, 260), new Actual(11, 260.001)), cinco));
        assertFalse(CambioSalario.sinCambio(List.of(new Actual(11, 255)), cinco));   // tarifa vieja: sí cambia
        assertFalse(CambioSalario.sinCambio(List.of(new Actual(10, 250), new Actual(11, 260)), cinco));
    }

    @Test
    void resumen() {
        assertEquals("Cambiar a 3 personas de JORNAL · $250.00 a JORNADA 5 HORAS · $260.00.",
                CambioSalario.resumen(List.of(new Actual(10, 250), new Actual(10, 250), new Actual(10, 250)), catalogo, cinco));
        assertEquals("Cambiar a 2 personas de varios salarios a JORNAL · $250.00.",
                CambioSalario.resumen(List.of(new Actual(10, 250), new Actual(11, 260)), catalogo, jornal));
        assertEquals("Cambiar a 1 persona a JORNAL · $250.00.",
                CambioSalario.resumen(List.of(new Actual(0, 0)), catalogo, jornal));
    }
}
