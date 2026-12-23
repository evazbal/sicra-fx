package mx.sicra.core.config;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Lo que la pantalla «Configuración de la aplicación» edita de {@code config.conf}. Las demás claves del archivo
 * (intervalo del Dashboard, catálogo fitosanitario, etc.) no se tocan al guardar.
 */
public record DatosInstalacion(String razonSocial, String hostBD, String dirRespaldos, String correoRespaldo,
        String dirReportes, String dirFichasTecnicas, String dirPdf, String dirImagenesFondo, String licencia) {

    /** Largo de la clave de licencia (XXXX-XXXX-XXXX-XXXX). */
    public static final int LARGO_LICENCIA = 19;

    /** Host cuando aún no hay archivo: el servidor en este mismo equipo. */
    public static final String HOST_LOCAL = "127.0.0.1";

    public DatosInstalacion {
        razonSocial = limpio(razonSocial).toUpperCase();
        hostBD = limpio(hostBD);
        dirRespaldos = limpio(dirRespaldos);
        correoRespaldo = limpio(correoRespaldo);
        dirReportes = limpio(dirReportes);
        dirFichasTecnicas = limpio(dirFichasTecnicas);
        dirPdf = limpio(dirPdf);
        dirImagenesFondo = limpio(dirImagenesFondo);
        licencia = limpio(licencia).toUpperCase();
    }

    /** Lee los valores de la configuración; sin archivo, todo vacío salvo el host local. */
    public static DatosInstalacion de(ConfigSiCRA c) {
        if (!c.disponible()) {
            return new DatosInstalacion("", HOST_LOCAL, "", "", "", "", "", "", "");
        }
        return new DatosInstalacion(c.get("razonsocial"), c.get("url"), c.get("respaldo"), c.get("correorespaldo"),
                c.get("reportpath"), c.get("dirfichastecnicas"), c.get("dirpdf"), c.get("imagenesfondo"),
                c.get("licencia"));
    }

    /** Lo obligatorio que falta, en el orden de la pantalla (vacío = se puede guardar). */
    public List<String> faltantes() {
        List<String> f = new ArrayList<>();
        if (hostBD.isEmpty()) {
            f.add("la IP del servidor de base de datos");
        }
        if (dirRespaldos.isEmpty()) {
            f.add("la carpeta de respaldos");
        }
        if (correoRespaldo.isEmpty()) {
            f.add("el correo para los respaldos");
        }
        if (dirReportes.isEmpty()) {
            f.add("la carpeta de reportes");
        }
        if (dirFichasTecnicas.isEmpty()) {
            f.add("la carpeta de fichas técnicas");
        }
        if (licencia.isEmpty()) {
            f.add("el número de licencia");
        }
        return f;
    }

    /** Claves de {@code config.conf} con sus valores, para {@link ConfigSiCRA#guardar}. */
    public Map<String, String> comoClaves() {
        Map<String, String> m = new LinkedHashMap<>();
        m.put("razonsocial", razonSocial);
        m.put("url", hostBD);
        m.put("respaldo", dirRespaldos);
        m.put("correorespaldo", correoRespaldo);
        m.put("reportpath", dirReportes);
        m.put("dirfichastecnicas", dirFichasTecnicas);
        m.put("dirpdf", dirPdf);
        m.put("imagenesfondo", dirImagenesFondo);
        m.put("licencia", licencia);
        return m;
    }

    /** Carpeta elegida con el separador al final, como la espera el resto de SiCRA ({@code reportpath + archivo}). */
    public static String carpeta(String ruta, String separador) {
        String r = limpio(ruta);
        return r.isEmpty() || r.endsWith(separador) ? r : r + separador;
    }

    private static String limpio(String s) {
        return s == null ? "" : s.trim();
    }
}
