package mx.sicra.core.municipios;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class UsosMunicipioTest {

    @Test
    void descripcionEnSingularYPlural() {
        assertEquals("", UsosMunicipio.NINGUNO.descripcion());
        assertFalse(UsosMunicipio.NINGUNO.enUso());
        assertEquals("1 predio", new UsosMunicipio(1, 0, 0, 0).descripcion());
        assertEquals("2 empleados y 1 contrato de renta", new UsosMunicipio(0, 2, 1, 0).descripcion());
        assertEquals("3 predios, 1 empleado y 2 estaciones climáticas", new UsosMunicipio(3, 1, 0, 2).descripcion());
        assertTrue(new UsosMunicipio(0, 0, 0, 1).enUso());
    }
}
