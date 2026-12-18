package mx.sicra.core.seguridad;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import org.junit.jupiter.api.Test;

class CifradoTest {

    @Test
    void cifrarYDescifrarDevuelveElOriginal() throws Exception {
        String texto = "Piña MD2 · prueba ñ";
        String cifrado = Cifrado.cifrar(texto);
        assertNotEquals(texto, cifrado);
        assertEquals(texto, Cifrado.descifrar(cifrado));
    }
}
