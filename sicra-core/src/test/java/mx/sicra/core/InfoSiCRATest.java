package mx.sicra.core;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import org.junit.jupiter.api.Test;

class InfoSiCRATest {

    @Test
    void laVersionLaPoneMavenAlCompilar() {
        String v = InfoSiCRA.version();
        assertNotEquals("desconocida", v);
        assertFalse(v.contains("${"), "el recurso no se filtró: " + v);
    }
}
