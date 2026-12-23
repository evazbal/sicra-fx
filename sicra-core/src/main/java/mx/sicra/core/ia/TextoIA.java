package mx.sicra.core.ia;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/**
 * Regla única para comparar textos de IA: la pantalla («¿el texto en pantalla es la interpretación guardada?») y la
 * verificación (huella del texto auditado) usan la misma normalización, así nunca discrepan por un {@code \r\n} de
 * MySQL o espacios en los extremos.
 */
public final class TextoIA {

    private TextoIA() {
    }

    public static String normalizar(String s) {
        return s == null ? "" : s.replace("\r\n", "\n").replace('\r', '\n').trim();
    }

    public static boolean mismoTexto(String a, String b) {
        if (a == null || b == null) {
            return false;
        }
        return normalizar(a).equals(normalizar(b));
    }

    /** SHA-256 en hexadecimal del texto normalizado. */
    public static String huella(String texto) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256")
                    .digest(normalizar(texto).getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(hash.length * 2);
            for (byte b : hash) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
