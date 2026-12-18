package mx.sicra.core.seguridad;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Comprueba que las credenciales se descifran, SIN imprimir nunca sus valores. */
class CredencialesTest {

    @Test
    void todasSeDescifranSinError() {
        assertFalse(Credenciales.usuarioBD().isBlank());
        assertFalse(Credenciales.contrasenaBD().isBlank());
        assertFalse(Credenciales.nombreBD().isBlank());
        assertFalse(Credenciales.usuarioCorreo().isBlank());
        assertFalse(Credenciales.contrasenaCorreo().isBlank());
        assertTrue(Credenciales.urlApiLicencias().startsWith("http"));
        assertFalse(Credenciales.claveApiLicencias().isBlank());
        assertTrue(Credenciales.urlActualizaciones().startsWith("http"));
        assertFalse(Credenciales.claveActualizaciones().isBlank());
    }

    @Test
    void laUrlJdbcUsaMariaDbElHostYLaLlavePublica() {
        String url = Credenciales.urlJdbc("10.1.2.3");
        assertTrue(url.startsWith("jdbc:mariadb:"));
        assertTrue(url.contains("10.1.2.3"));
        assertTrue(url.contains("allowPublicKeyRetrieval=true"));
    }
}
