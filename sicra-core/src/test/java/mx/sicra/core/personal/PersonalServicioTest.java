package mx.sicra.core.personal;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Set;
import mx.sicra.core.servicio.ErrorNegocio;
import org.junit.jupiter.api.Test;

/** Reglas de {@link PersonalServicio} y {@link YaAgregados}. */
class PersonalServicioTest {

    final Empleado ana = new Empleado(1, "ANA", 2, "HUEYAPAN");
    final Empleado beto = new Empleado(2, "BETO", 1, "SOTEAPAN");
    final Empleado caro = new Empleado(3, "CARO", 1, "SOTEAPAN");
    final Salario manana = new Salario(453, "ENCARGADO DE PERSONAL(MAÑANA)", 900, 302);
    final Salario tarde = new Salario(454, "ENCARGADO DE PERSONAL(TARDE)", 901, 181.35);

    @Test
    void sinRepetirBloqueaALasQueYaEstan() {
        YaAgregados ya = YaAgregados.sinRepetir(List.of(2));
        assertTrue(ya.bloqueado(2));
        assertEquals(Set.of(2), ya.bloqueados());
        SeleccionPersonal s = PersonalServicio.seleccion(List.of(ana, beto, ana), manana, ya);
        assertEquals(List.of(ana), s.empleados());
        assertArrayEquals(new int[]{1}, s.ids());
        assertTrue(s.descartados().isEmpty());
    }

    @Test
    void conOtroSalarioSeAgregaConElMismoSeDescarta() {
        YaAgregados ya = YaAgregados.conSalarios(Map.of(1, List.of(453), 2, List.of(454)));
        assertFalse(ya.bloqueado(1));
        assertTrue(ya.esta(1));
        assertTrue(ya.bloqueados().isEmpty());
        // Turno de tarde: ANA (estaba en la mañana) sí; BETO ya tenía tarde → descartado; CARO nueva.
        SeleccionPersonal s = PersonalServicio.seleccion(List.of(ana, beto, caro), tarde, ya);
        assertEquals(List.of(ana, caro), s.empleados());
        assertEquals(List.of(beto), s.descartados());
        assertEquals("La persona marcada ya tiene el salario «ENCARGADO DE PERSONAL(TARDE)» en esta lista. "
                + "Para un segundo turno, elija otro salario.",
                assertThrows(ErrorNegocio.class, () -> PersonalServicio.seleccion(List.of(beto), tarde, ya)).getMessage());
    }

    @Test
    void sinPersonasOSinSalarioNoSeDevuelve() {
        assertEquals("Marque al menos una persona.", assertThrows(ErrorNegocio.class,
                () -> PersonalServicio.seleccion(List.of(), manana, YaAgregados.NINGUNO)).getMessage());
        assertEquals("Marque al menos una persona.", assertThrows(ErrorNegocio.class,
                () -> PersonalServicio.seleccion(List.of(beto), manana, YaAgregados.sinRepetir(List.of(2)))).getMessage());
        assertEquals("Elija el tipo de salario.", assertThrows(ErrorNegocio.class,
                () -> PersonalServicio.seleccion(List.of(ana), null, YaAgregados.NINGUNO)).getMessage());
    }

    @Test
    void salarioPropuestoPorInsumo() {
        assertEquals(tarde, PersonalServicio.propuesto(List.of(manana, tarde), 454).orElseThrow());
        assertTrue(PersonalServicio.propuesto(List.of(manana), 454).isEmpty());   // ya no existe o se dio de baja
    }

    @Test
    void textoDelSalarioConDosDecimales() {
        assertEquals("ENCARGADO DE PERSONAL(MAÑANA) · $302.00", manana.texto());
        assertEquals("ENCARGADO DE PERSONAL(TARDE) · $181.35", tarde.texto());
    }
}
