package mx.sicra.core.fitosanitario;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import javax.imageio.ImageIO;
import mx.sicra.core.servicio.ErrorNegocio;

/**
 * Reglas del módulo Fitosanitario integral: FUENTE ÚNICA para la pantalla JavaFX, la de Swing y el catálogo. Las
 * opciones de cada lista, qué renglones cuentan, los valores por omisión, lo que se revisa antes de guardar y cómo se
 * guarda una foto.
 */
public final class ReglasFito {

    public static final String NIVEL_POR_OMISION = "MEDIO";
    public static final String TIPO_RELACION_POR_OMISION = "VECTOR_DE";
    /** Lado mayor de una foto al guardarla, en píxeles. */
    public static final int FOTO_LADO_MAXIMO = 1600;

    public static final List<String> ESTATUS = List.of("CLAVE", "OCASIONAL", "CUARENTENARIA", "VIGILANCIA");
    public static final List<String> POTENCIAL = List.of("BAJO", "MEDIO", "ALTO", "CATASTROFICO");
    public static final List<String> UNIDADES = List.of("PLANTA", "%PLANTAS", "%COBERTURA", "TRAMPA", "RAIZ");
    public static final List<String> ESTADOS = List.of("BORRADOR_IA", "BORRADOR", "VALIDADA");
    public static final List<String> ORIGENES = List.of("IA", "MANUAL");
    public static final List<String> FACTORES = List.of("N_ALTO", "K_BAJO", "CA_BAJO", "MG_BAJO", "B_BAJO",
            "ESTRES_HIDRICO", "PH_ALTO", "PH_BAJO", "EXCESO_HUMEDAD");
    public static final List<String> NIVELES = List.of("BAJO", "MEDIO", "ALTO");
    public static final List<String> OPERADORES = List.of(">=", ">", "<=", "<", "=");
    public static final List<String> SISTEMAS = List.of("IRAC", "FRAC", "HRAC");
    public static final List<String> TIPOS_RELACION = List.of("VECTOR_DE", "TRANSMITIDA_POR", "FACILITADOR",
            "ANTAGONISTA", "HOSPEDERO_ALTERNO");

    private ReglasFito() {
    }

    /** «Es vector de», «Transmitida por»…, para mostrar. */
    public static String tipoRelacionLegible(String tipo) {
        return switch (Textos.limpio(tipo)) {
            case "VECTOR_DE" -> "Es vector de";
            case "TRANSMITIDA_POR" -> "Transmitida por";
            case "FACILITADOR" -> "Facilitador de";
            case "ANTAGONISTA" -> "Antagonista de";
            case "HOSPEDERO_ALTERNO" -> "Hospedero alterno";
            default -> Textos.limpio(tipo);
        };
    }

    /**
     * Deja solo los renglones que cuentan: umbral con etapa, valor o texto; control con ingrediente activo;
     * predisposición con factor; relación con otro agente (no consigo mismo).
     */
    public static CapturaFito depurar(CapturaFito c) {
        Ficha f = c.ficha();
        List<Umbral> u = f.umbrales().stream().filter(x -> !x.vacio()).toList();
        List<Control> k = f.controles().stream().filter(x -> !x.vacio()).toList();
        List<Predisposicion> p = f.predisposiciones().stream().filter(x -> !x.vacio()).toList();
        int yo = c.agente().id();
        List<Relacion> r = c.relaciones().stream()
                .filter(x -> x.idAgenteRel() > 0 && (yo <= 0 || x.idAgenteRel() != yo)).toList();
        return new CapturaFito(c.agente(), f.conHijos(u, k, p), r);
    }

    /** Revisa la captura (ya depurada) antes de guardar; el mensaje es para el usuario. */
    public static void validar(CapturaFito c) {
        Agente a = c.agente();
        if (a.nombreComun().isEmpty()) {
            throw new ErrorNegocio("Capture el nombre común del agente.");
        }
        largo("El nombre común", a.nombreComun(), 150);
        largo("El nombre científico", a.nombreCientifico(), 160);
        largo("El autor del taxón", a.autor(), 120);
        largo("El subtipo", a.subtipo(), 60);
        largo("El orden", a.ordenTax(), 80);
        largo("La familia", a.familiaTax(), 100);
        largo("El agente causal", a.agenteCausal(), 200);
        Ficha f = c.ficha();
        if (f.idCultivo() <= 0) {
            throw new ErrorNegocio("Elija el cultivo de la ficha.");
        }
        opcion("El estatus en la zona", f.estatusZona(), ESTATUS);
        opcion("El potencial de daño", f.potencialDano(), POTENCIAL);
        opcion("El estado de la ficha", f.estado(), ESTADOS);
        opcion("El origen de la ficha", f.origen(), ORIGENES);
        largo("La nota de daño", f.potencialDanoNota(), 255);
        largo("La unidad de monitoreo", f.unidadMonitoreo(), 40);
        largo("El autor de la ficha", f.autorFicha(), 120);
        for (Umbral u : f.umbrales()) {
            if (!u.operador().isEmpty() && !OPERADORES.contains(u.operador())) {
                throw new ErrorNegocio("Operador de umbral no válido: «" + u.operador() + "».");
            }
            if (u.valor() != null && Math.abs(u.valor()) >= 10_000_000) {
                throw new ErrorNegocio("El valor de un umbral admite hasta 7 enteros y 3 decimales.");
            }
            largo("El texto de un umbral", u.texto(), 255);
            largo("Las notas de un umbral", u.notas(), 255);
        }
        for (Control k : f.controles()) {
            largo("El ingrediente activo", k.ingrediente(), 150);
            opcion("El sistema de grupo de «" + k.ingrediente() + "»", k.sistema(), SISTEMAS);
            largo("El código de grupo", k.codigo(), 20);
            largo("La dosis", k.dosis(), 120);
            largo("El momento", k.momento(), 160);
            largo("Las notas de un control", k.notas(), 255);
            if ((k.phiDias() != null && k.phiDias() < 0) || (k.reentradaHoras() != null && k.reentradaHoras() < 0)) {
                throw new ErrorNegocio("El PHI y la reentrada de «" + k.ingrediente() + "» no pueden ser negativos.");
            }
        }
        Set<String> factores = new HashSet<>();
        for (Predisposicion p : f.predisposiciones()) {
            if (!factores.add(p.factor())) {
                throw new ErrorNegocio("El factor «" + p.factor() + "» está repetido en Predisposición.");
            }
            largo("El factor", p.factor(), 30);
            opcion("El nivel de «" + p.factor() + "»", p.nivel(), NIVELES);
            largo("Las notas de una predisposición", p.notas(), 255);
        }
        Set<String> rel = new HashSet<>();
        for (Relacion r : c.relaciones()) {
            if (!rel.add(r.idAgenteRel() + "|" + r.tipo())) {
                throw new ErrorNegocio("La relación «" + tipoRelacionLegible(r.tipo()) + " " + r.agenteRel()
                        + "» está repetida.");
            }
            opcion("El tipo de relación", r.tipo(), TIPOS_RELACION);
            largo("Las notas de una relación", r.notas(), 255);
        }
    }

    private static void largo(String que, String s, int max) {
        if (s.length() > max) {
            throw new ErrorNegocio(que + " admite hasta " + max + " caracteres.");
        }
    }

    private static void opcion(String que, String s, List<String> validas) {
        if (!s.isEmpty() && !validas.contains(s)) {
            throw new ErrorNegocio(que + " no es válido: «" + s + "».");
        }
    }

    /**
     * La foto como se guarda: JPEG con el lado mayor a lo más {@link #FOTO_LADO_MAXIMO} px (fondo blanco si traía
     * transparencia). Si no se puede leer como imagen se rechaza.
     */
    public static byte[] fotoParaGuardar(byte[] original) {
        try {
            BufferedImage img = original == null ? null : ImageIO.read(new ByteArrayInputStream(original));
            if (img == null) {
                throw new ErrorNegocio("El archivo no es una imagen JPG o PNG que se pueda leer.");
            }
            int w = img.getWidth();
            int h = img.getHeight();
            double sc = Math.min(1.0, (double) FOTO_LADO_MAXIMO / Math.max(w, h));
            int nw = Math.max(1, (int) Math.round(w * sc));
            int nh = Math.max(1, (int) Math.round(h * sc));
            BufferedImage dst = new BufferedImage(nw, nh, BufferedImage.TYPE_INT_RGB);
            Graphics2D g = dst.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.setColor(Color.WHITE);
            g.fillRect(0, 0, nw, nh);
            g.drawImage(img, 0, 0, nw, nh, null);
            g.dispose();
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            ImageIO.write(dst, "jpg", bos);
            return bos.toByteArray();
        } catch (java.io.IOException e) {
            throw new ErrorNegocio("No se pudo leer la imagen: " + e.getMessage());
        }
    }

    /** Las etiquetas de las etapas para un combo: «(general)» primero. */
    public static List<String> opcionesEtapa(java.util.Map<Integer, String> etapas) {
        List<String> l = new ArrayList<>();
        l.add(ETAPA_GENERAL);
        l.addAll(etapas.values());
        return l;
    }

    public static final String ETAPA_GENERAL = "(general)";

    /** La etiqueta de una foto: sin espacios sobrantes y a lo más 120 caracteres (la columna). */
    public static String etiquetaFoto(String s) {
        String e = Textos.limpio(s);
        return e.length() > 120 ? e.substring(0, 120) : e;
    }
}
