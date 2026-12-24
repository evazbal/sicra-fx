package mx.sicra.core.fitosanitario;

import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.Signature;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;

/**
 * Firma y verificación del paquete de catálogo fitosanitario (RSA / SHA-256). La clave PÚBLICA va embebida y con ella
 * cualquier equipo verifica que el catálogo lo firmó la instancia maestra; la PRIVADA vive solo en la maestra, en un
 * archivo fuera del repositorio.
 */
public final class CatalogoFirma {

    /** Clave pública RSA (X.509, Base64) de la maestra. */
    public static final String PUBLIC_KEY_B64 =
            "MIIBIjANBgkqhkiG9w0BAQEFAAOCAQ8AMIIBCgKCAQEArOgLzzgpo5dZU/e1bHhU5BozsV2tG+bY4O7dR0HG"
            + "/577EIdv+FYBAEhVWvUeDbtSLZe57yUgbnZ4OVBDJaTV1A/m+rmb+gG5p7Vn9c8QZNxKbPTao2EMJiSs6oxCP4"
            + "akx1Iszc6jbNJTrGq8s7yHlATaGKxDJ2gP8JNYz3+3SCXZax1KnJKwbnhfg5JugyGYJym2cCDPuOVv6oRGc2lw"
            + "/P7ggxYBqtCoLPcLbTvxVJq7JCmtLBqtql2Toabx073LTxZjTIroJc/aW3B7Hh7CWOKlaxCbsVnwF3e3mI8s7GE"
            + "WzWQB7V/9GtOCBcAURJuXLqXJuJcjLnifHksiKZbezwIDAQAB";

    private static final String ALGO = "SHA256withRSA";

    private CatalogoFirma() {
    }

    public static byte[] firmar(byte[] datos, PrivateKey privada) throws Exception {
        Signature s = Signature.getInstance(ALGO);
        s.initSign(privada);
        s.update(datos);
        return s.sign();
    }

    /** Con la clave pública embebida. Nunca lanza: ante cualquier falla, {@code false}. */
    public static boolean verificar(byte[] datos, byte[] firma) {
        try {
            Signature s = Signature.getInstance(ALGO);
            s.initVerify(publicaEmbebida());
            s.update(datos);
            return s.verify(firma);
        } catch (Exception e) {
            return false;
        }
    }

    public static PublicKey publicaEmbebida() throws Exception {
        return KeyFactory.getInstance("RSA")
                .generatePublic(new X509EncodedKeySpec(Base64.getDecoder().decode(PUBLIC_KEY_B64)));
    }

    /** Desde el archivo de la maestra (PKCS8 en Base64). */
    public static PrivateKey cargarPrivada(Path archivo) throws Exception {
        byte[] der = Base64.getDecoder().decode(Files.readString(archivo).strip());
        return KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(der));
    }

    public static boolean hayClavePrivada(Path archivo) {
        return archivo != null && Files.isReadable(archivo);
    }
}
