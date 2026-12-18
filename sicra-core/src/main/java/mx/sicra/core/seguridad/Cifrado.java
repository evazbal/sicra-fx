package mx.sicra.core.seguridad;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.spec.SecretKeySpec;

/**
 * Cifrado simétrico (AES) de los valores sensibles de SiCRA: credenciales, licencia, etc.
 *
 * <p>Mismo algoritmo y llave que {@code Controlador.EncryptionUtil} de Pineapple, para que los valores
 * cifrados existentes sigan siendo válidos. Pineapple delega aquí: una sola implementación.</p>
 */
public final class Cifrado {

    private static final String LLAVE = "HG+A3Mdhx+xjQA51HMAetZWCLfSAwN/8LQgmYSYThT0=";
    private static final String ALGORITMO = "AES";

    private Cifrado() {
    }

    private static SecretKeySpec llave() {
        return new SecretKeySpec(Base64.getDecoder().decode(LLAVE), ALGORITMO);
    }

    /** Cifra el texto y lo devuelve en Base64. */
    public static String cifrar(String texto) throws GeneralSecurityException {
        Cipher c = Cipher.getInstance(ALGORITMO);
        c.init(Cipher.ENCRYPT_MODE, llave());
        return Base64.getEncoder().encodeToString(c.doFinal(texto.getBytes(StandardCharsets.UTF_8)));
    }

    /** Descifra un valor en Base64 producido por {@link #cifrar(String)}. */
    public static String descifrar(String cifradoBase64) throws GeneralSecurityException {
        Cipher c = Cipher.getInstance(ALGORITMO);
        c.init(Cipher.DECRYPT_MODE, llave());
        return new String(c.doFinal(Base64.getDecoder().decode(cifradoBase64)), StandardCharsets.UTF_8);
    }
}
