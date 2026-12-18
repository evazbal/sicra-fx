package mx.sicra.core.seguridad;

import java.security.GeneralSecurityException;

/**
 * Credenciales y direcciones de servicio de SiCRA, guardadas cifradas con {@link Cifrado}.
 *
 * <p>Fuente única: {@code Controlador.SecureCredentials} de Pineapple delega en esta clase. La base de
 * datos solo aporta el <i>host</i> (de {@code config.conf}); usuario, contraseña y el resto de la URL JDBC
 * vienen de aquí. Este módulo vive en un repositorio PRIVADO.</p>
 */
public final class Credenciales {

    private static final String USUARIO_BD = "Y228lJZWSDCv3gfk5UAWNA==";
    private static final String CONTRASENA_BD = "hORvmpS+r0pqQiTAWQdToQ==";
    private static final String URL_JDBC_PREFIJO = "MAkTUXlO1gnosLLmsxaPtg==";
    private static final String URL_JDBC_SUFIJO = "v41I8EKqs7arS+zE7fHphRE4f6e2kqFNSwlULVirVDw=";
    private static final String NOMBRE_BD = "DwuPZhbq7w/52lL5i6tuvg==";
    private static final String USUARIO_CORREO = "RxS7OCCnDZx6Ca/USMvrnVDEPdXkU8Va4sEUHGhoTwI=";
    private static final String CONTRASENA_CORREO = "EW1V3UPfvJkdSx5vUDU53qNm+bApqAY8iOPsj76+Bns=";
    /** API de licencias (HTTPS por Tailscale Funnel): validar/activar desde todas las instalaciones. */
    private static final String URL_API_LICENCIAS = "2ziJKS8kHWbLM7iTt7vdHbUwWVFxTJSnbbO2gxDgjwoK8IzdGYr2cFzENxEGz9cx";
    private static final String CLAVE_API_LICENCIAS = "U6Mjae2F37bF2fXSh2+Ete6NjxC8OmDOkmFmM2jpkrDjz3ATkF8qFVxlvu+2+Msco2b5sCmoBjyI4+yPvr4Gew==";
    /** Canal de actualización de SiCRA (nginx detrás de Tailscale Funnel). */
    private static final String URL_ACTUALIZACIONES = "DjxMogHNNWP+c+vW/9BYdJZycYkkXB7gMvuGN9mdwfpuBgou3Zv1yC7ih2XGkxFl";
    private static final String CLAVE_ACTUALIZACIONES = "r/IQTp/3EVTC87e8Nvo4oSg54Z2MnOk3A91S2MnLhyVKuzKtSp1IvV9hgwXr6R0+o2b5sCmoBjyI4+yPvr4Gew==";

    private Credenciales() {
    }

    private static String descifrar(String valor) {
        try {
            return Cifrado.descifrar(valor);
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            throw new IllegalStateException("No se pudo descifrar una credencial de SiCRA", e);
        }
    }

    public static String usuarioBD() {
        return descifrar(USUARIO_BD);
    }

    public static String contrasenaBD() {
        return descifrar(CONTRASENA_BD);
    }

    /** Inicio de la URL JDBC, siempre con el esquema {@code jdbc:mariadb:} (conector MariaDB). */
    public static String urlJdbcPrefijo() {
        String url = descifrar(URL_JDBC_PREFIJO);
        if (url != null && url.startsWith("jdbc:mysql:")) {
            url = url.replaceFirst("jdbc:mysql:", "jdbc:mariadb:");
        }
        return url;
    }

    /** Final de la URL JDBC (puerto, base y parámetros) con {@code allowPublicKeyRetrieval=true}. */
    public static String urlJdbcSufijo() {
        String url = descifrar(URL_JDBC_SUFIJO);
        if (url != null && !url.contains("allowPublicKeyRetrieval")) {
            url += url.contains("?") ? "&allowPublicKeyRetrieval=true" : "?allowPublicKeyRetrieval=true";
        }
        return url;
    }

    /** URL JDBC completa hacia el servidor {@code host} (el valor {@code url} de {@code config.conf}). */
    public static String urlJdbc(String host) {
        return urlJdbcPrefijo() + host + urlJdbcSufijo();
    }

    public static String nombreBD() {
        return descifrar(NOMBRE_BD);
    }

    public static String usuarioCorreo() {
        return descifrar(USUARIO_CORREO);
    }

    public static String contrasenaCorreo() {
        return descifrar(CONTRASENA_CORREO);
    }

    public static String urlApiLicencias() {
        return descifrar(URL_API_LICENCIAS);
    }

    public static String claveApiLicencias() {
        return descifrar(CLAVE_API_LICENCIAS);
    }

    public static String urlActualizaciones() {
        return descifrar(URL_ACTUALIZACIONES);
    }

    public static String claveActualizaciones() {
        return descifrar(CLAVE_ACTUALIZACIONES);
    }
}
