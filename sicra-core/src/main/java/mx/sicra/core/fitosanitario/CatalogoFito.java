package mx.sicra.core.fitosanitario;

import static mx.sicra.core.fitosanitario.Textos.oNull;

import com.fasterxml.jackson.annotation.JsonAutoDetect;
import com.fasterxml.jackson.annotation.PropertyAccessor;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.security.PrivateKey;
import java.text.Normalizer;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;
import mx.sicra.core.config.ConfigSiCRA;
import mx.sicra.core.fitosanitario.PaqueteCatalogo.AgenteBundle;
import mx.sicra.core.fitosanitario.PaqueteCatalogo.BundleCatalogo;
import mx.sicra.core.fitosanitario.PaqueteCatalogo.ControlBundle;
import mx.sicra.core.fitosanitario.PaqueteCatalogo.FichaBundle;
import mx.sicra.core.fitosanitario.PaqueteCatalogo.FotoBundle;
import mx.sicra.core.fitosanitario.PaqueteCatalogo.PredispBundle;
import mx.sicra.core.fitosanitario.PaqueteCatalogo.RelacionBundle;
import mx.sicra.core.fitosanitario.PaqueteCatalogo.SobreFirmado;
import mx.sicra.core.fitosanitario.PaqueteCatalogo.UmbralBundle;
import mx.sicra.core.seguridad.Credenciales;

/**
 * Catálogo fitosanitario MAESTRO actualizable. La instancia maestra (la que tiene la clave privada) {@link #publicar
 * publica} un paquete FIRMADO; cualquier equipo lo sincroniza de forma ADITIVA: agrega lo nuevo, actualiza lo del
 * catálogo que no se editó aquí y respeta lo creado o editado localmente. Cada sincronización y cada publicación corre
 * en UNA transacción: si algo falla, la base queda como estaba.
 */
public class CatalogoFito {

    /** Cómo terminó una operación del catálogo; el mensaje es para el usuario. */
    public record Resultado(boolean ok, String mensaje) {

        static Resultado ok(String m) {
            return new Resultado(true, m);
        }

        static Resultado error(String m) {
            return new Resultado(false, m);
        }
    }

    /** Cultivo de las fichas de los paquetes viejos (solo piña). */
    private static final int PINA = 1;
    private static final String ARCHIVO_CANAL = "catalogo_fitosanitario.json";

    private final FitoRepositorio repo;
    private final ConfigSiCRA config;
    private final Supplier<String> hardwareId;
    private final ObjectMapper mapper = nuevoMapper();

    /** @param hardwareId el ID de hardware de este equipo (solo informativo; lo da el anfitrión). */
    public CatalogoFito(Supplier<String> hardwareId) {
        this(new FitoDAO(), ConfigSiCRA.predeterminada(), hardwareId);
    }

    public CatalogoFito(FitoRepositorio repo, ConfigSiCRA config, Supplier<String> hardwareId) {
        this.repo = repo;
        this.config = config;
        this.hardwareId = hardwareId == null ? () -> "" : hardwareId;
    }

    static ObjectMapper nuevoMapper() {
        ObjectMapper m = new ObjectMapper();
        m.setVisibility(PropertyAccessor.FIELD, JsonAutoDetect.Visibility.ANY);
        m.setVisibility(PropertyAccessor.GETTER, JsonAutoDetect.Visibility.NONE);
        m.setVisibility(PropertyAccessor.IS_GETTER, JsonAutoDetect.Visibility.NONE);
        m.disable(SerializationFeature.FAIL_ON_EMPTY_BEANS);
        m.configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
        return m;
    }

    // ============================================================== configuración

    private String cfg(String clave) {
        String v = config.get(clave);
        return v == null || v.isBlank() ? null : v.strip();
    }

    public String hardwareIdActual() {
        try {
            String h = hardwareId.get();
            return h == null ? "" : h;
        } catch (RuntimeException e) {
            return "";
        }
    }

    public String hwidMaestraConfigurada() {
        return cfg("catalogo_maestro_hwid");
    }

    /** ¿El hardware ID coincide con el de la maestra? Solo informativo: en Linux el ID no es estable. */
    public boolean esInstanciaMaestra() {
        String h = hwidMaestraConfigurada();
        return h != null && h.equals(hardwareIdActual());
    }

    public Path archivoClavePrivada() {
        String p = cfg("catalogo_clave_privada");
        return Paths.get(p == null ? "sicra_catalogo_privkey.b64" : p);
    }

    /** Puede publicar quien tiene la clave privada del catálogo (solo la maestra; no se versiona ni se embarca). */
    public boolean puedePublicar() {
        return CatalogoFirma.hayClavePrivada(archivoClavePrivada());
    }

    public boolean passwordConfigurada() {
        return cfg("catalogo_maestro_passhash") != null;
    }

    /** Sin contraseña maestra configurada no se exige. */
    public boolean validarPassword(String pass) {
        String h = cfg("catalogo_maestro_passhash");
        return h == null || h.equals(sha256b64(pass == null ? "" : pass));
    }

    /** URL del catálogo (clave {@code catalogo_url}), o null. */
    public String catalogoUrlConfigurada() {
        return cfg("catalogo_url");
    }

    /** Ruta donde la maestra deja el catálogo para que lo sirva el canal (clave {@code catalogo_destino_prod}), o null. */
    public String destinoProdConfigurado() {
        return cfg("catalogo_destino_prod");
    }

    // ================================================================== publicar

    /**
     * PROMUEVE todas las fichas a catálogo SICRA con la versión siguiente y escribe el paquete firmado en
     * {@code destino} (y su copia comprimida {@code .gz}). Si no se pudo escribir, la base no cambia.
     */
    public Resultado publicar(Path destino, String password) {
        Path clave = archivoClavePrivada();
        if (!CatalogoFirma.hayClavePrivada(clave)) {
            return Resultado.error("No se encontró la clave privada del catálogo (" + clave
                    + "). Solo la instancia maestra la tiene.");
        }
        if (!validarPassword(password)) {
            return Resultado.error("Contraseña maestra incorrecta.");
        }
        PrivateKey priv;
        try {
            priv = CatalogoFirma.cargarPrivada(clave);
        } catch (Exception e) {
            return Resultado.error("No se pudo leer la clave privada: " + e.getMessage());
        }
        try {
            return repo.enTransaccion(r -> {
                try {
                    return publicar(r, priv, destino);
                } catch (IOException | java.security.GeneralSecurityException e) {
                    throw new java.sql.SQLException(e.getMessage(), e);
                } catch (Exception e) {
                    throw new java.sql.SQLException(e.getMessage(), e);
                }
            });
        } catch (Exception e) {
            return Resultado.error("Error al publicar: " + e.getMessage());
        }
    }

    private Resultado publicar(FitoRepositorio r, PrivateKey priv, Path destino) throws Exception {
        List<Agente> agentes = r.todosLosAgentes();
        int version = agentes.stream().mapToInt(a -> a.catalogo().version()).max().orElse(0) + 1;
        BundleCatalogo b = new BundleCatalogo();
        b.version = version;
        b.generado = LocalDateTime.now().toString();
        Map<Integer, String> clavePorId = new HashMap<>();
        for (Agente a : agentes) {
            String clave = a.catalogo().clave() != null && !a.catalogo().clave().isBlank() ? a.catalogo().clave()
                    : slug(!a.nombreCientifico().isEmpty() ? a.nombreCientifico() : a.nombreComun());
            clavePorId.put(a.id(), clave);
            r.catalogoAgente(a.id(), new Catalogo(clave, Catalogo.SICRA, version, false));
            AgenteBundle ab = new AgenteBundle();
            ab.claveCatalogo = clave;
            ab.nombreComun = a.nombreComun();
            ab.nombreCientifico = oNull(a.nombreCientifico());
            ab.autor = oNull(a.autor());
            ab.tipoAgente = a.tipo().name();
            ab.subtipo = oNull(a.subtipo());
            ab.ordenTax = oNull(a.ordenTax());
            ab.familiaTax = oNull(a.familiaTax());
            ab.agenteCausal = oNull(a.agenteCausal());
            ab.esVector = a.esVector();
            ab.morfologia = oNull(a.morfologia());
            ab.biologiaCiclo = oNull(a.biologiaCiclo());
            for (Ficha f : r.fichasDeAgente(a.id())) {
                r.catalogoFicha(f.id(), new Catalogo(null, Catalogo.SICRA, version, false));
                FichaBundle fb = aBundle(f);
                ab.fichas.add(fb);
                if (f.idCultivo() == PINA) {
                    ab.ficha = fb;
                }
            }
            for (Foto ft : r.fotos(a.id())) {
                String cf = ft.catalogo().clave() != null && !ft.catalogo().clave().isBlank() ? ft.catalogo().clave()
                        : clave + "-f" + ft.id();
                r.catalogoFoto(ft.id(), new Catalogo(cf, Catalogo.SICRA, version, false));
                byte[] bytes = r.imagen(ft.id());
                if (bytes == null) {
                    continue;
                }
                FotoBundle fb = new FotoBundle();
                fb.claveFoto = cf;
                fb.etiqueta = oNull(ft.etiqueta());
                fb.orden = ft.orden();
                fb.imagenB64 = Base64.getEncoder().encodeToString(bytes);
                ab.fotos.add(fb);
            }
            b.agentes.add(ab);
        }
        for (Agente a : agentes) {
            for (Relacion rel : r.relaciones(a.id())) {
                RelacionBundle rb = new RelacionBundle();
                rb.claveOrigen = clavePorId.get(a.id());
                rb.claveRel = clavePorId.get(rel.idAgenteRel());
                rb.tipoRelacion = rel.tipo();
                rb.notas = oNull(rel.notas());
                if (rb.claveOrigen != null && rb.claveRel != null) {
                    b.relaciones.add(rb);
                }
            }
        }
        byte[] json = mapper.writeValueAsBytes(b);
        SobreFirmado sobre = new SobreFirmado();
        sobre.version = version;
        sobre.generado = b.generado;
        sobre.payloadB64 = Base64.getEncoder().encodeToString(json);
        sobre.firmaB64 = Base64.getEncoder().encodeToString(CatalogoFirma.firmar(json, priv));
        byte[] sobreBytes = mapper.writerWithDefaultPrettyPrinter().writeValueAsBytes(sobre);
        Files.write(destino, sobreBytes);
        Path gz = Paths.get(destino + ".gz");
        try (GZIPOutputStream o = new GZIPOutputStream(Files.newOutputStream(gz))) {
            o.write(sobreBytes);
        }
        return Resultado.ok("Catálogo publicado v" + version + " con " + b.agentes.size() + " fichas en:\n"
                + destino.toAbsolutePath() + "\n(+ " + gz.getFileName() + ": " + (sobreBytes.length / 1024)
                + " KB → " + (Files.size(gz) / 1024) + " KB comprimido)");
    }

    // =============================================================== sincronizar

    /** Desde un archivo .json o .json.gz. */
    public Resultado sincronizar(Path origen) {
        if (origen == null || !Files.isReadable(origen)) {
            return Resultado.error("No se encontró el paquete de catálogo: " + origen);
        }
        try {
            return fusionar(Files.readAllBytes(origen));
        } catch (IOException e) {
            return Resultado.error("Error al leer el paquete: " + e.getMessage());
        }
    }

    /** Descarga el catálogo de una URL y lo fusiona. */
    public Resultado sincronizarDesdeURL(String url) {
        if (url == null || url.isBlank()) {
            return Resultado.error("No hay URL de catálogo configurada.");
        }
        try {
            HttpClient c = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15)).build();
            HttpResponse<byte[]> resp = c.send(HttpRequest.newBuilder(URI.create(url.strip()))
                    .timeout(Duration.ofSeconds(120)).GET().build(), HttpResponse.BodyHandlers.ofByteArray());
            if (resp.statusCode() != 200) {
                return Resultado.error("HTTP " + resp.statusCode() + " al descargar el catálogo.");
            }
            return fusionar(resp.body());
        } catch (Exception e) {
            return Resultado.error("No se pudo descargar el catálogo: " + e.getMessage());
        }
    }

    /** Descarga del canal oficial de actualización (prefiere la copia comprimida) y lo fusiona. */
    public Resultado sincronizarDesdeCanal() {
        try {
            String base = Credenciales.urlActualizaciones();
            if (base == null || base.isBlank()) {
                return Resultado.error("No hay canal de actualización configurado.");
            }
            if (base.endsWith("/")) {
                base = base.substring(0, base.length() - 1);
            }
            String llave = Credenciales.claveActualizaciones();
            HttpClient c = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15)).build();
            HttpResponse<byte[]> resp = descargar(c, base + "/" + ARCHIVO_CANAL + ".gz", llave);
            if (resp.statusCode() == 404) {
                resp = descargar(c, base + "/" + ARCHIVO_CANAL, llave);
            }
            if (resp.statusCode() == 404) {
                return Resultado.error("El canal aún no tiene catálogo publicado (404).");
            }
            if (resp.statusCode() != 200) {
                return Resultado.error("HTTP " + resp.statusCode() + " al descargar del canal oficial.");
            }
            return fusionar(resp.body());
        } catch (Exception e) {
            return Resultado.error("No se pudo actualizar del canal: " + e.getMessage());
        }
    }

    private static HttpResponse<byte[]> descargar(HttpClient c, String url, String llave) throws Exception {
        return c.send(HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(120))
                .header("X-API-Key", llave).GET().build(), HttpResponse.BodyHandlers.ofByteArray());
    }

    /** Verifica la firma y fusiona el paquete en una transacción. Sin firma válida no toca la base. */
    Resultado fusionar(byte[] datos) {
        BundleCatalogo b;
        try {
            SobreFirmado sobre = mapper.readValue(descomprimirSiGz(datos), SobreFirmado.class);
            byte[] json = Base64.getDecoder().decode(sobre.payloadB64);
            if (!CatalogoFirma.verificar(json, Base64.getDecoder().decode(sobre.firmaB64))) {
                return Resultado.error("Firma inválida: el catálogo NO proviene de la maestra. "
                        + "Se rechazó sin tocar la base.");
            }
            b = mapper.readValue(json, BundleCatalogo.class);
        } catch (Exception e) {
            return Resultado.error("El paquete de catálogo no se pudo leer: " + e.getMessage());
        }
        try {
            return repo.enTransaccion(r -> fusionar(r, b));
        } catch (Exception e) {
            return Resultado.error("Error al sincronizar (no se cambió nada): " + e.getMessage());
        }
    }

    /** La fusión ya verificada; pública en el paquete para las pruebas. */
    static Resultado fusionar(FitoRepositorio r, BundleCatalogo b) throws java.sql.SQLException {
        int nuevas = 0;
        int actualizadas = 0;
        int respetadas = 0;
        int omitidas = 0;
        for (AgenteBundle ab : b.agentes) {
            int idAgente = agenteBase(r, ab, b.version);
            List<FichaBundle> fichas = ab.fichas != null && !ab.fichas.isEmpty() ? ab.fichas
                    : ab.ficha != null ? List.of(ab.ficha) : List.of();
            for (FichaBundle fb : fichas) {
                Integer idC = fb.cultivoNombre != null && !fb.cultivoNombre.isBlank()
                        ? r.cultivoPorNombre(fb.cultivoNombre).orElse(null) : Integer.valueOf(PINA);
                if (idC == null) {
                    omitidas++;
                    continue;
                }
                Ficha local = r.ficha(idAgente, idC).orElse(null);
                Catalogo k = new Catalogo(null, Catalogo.SICRA, b.version, false);
                if (local == null) {
                    int id = r.guardarFicha(deBundle(fb, idAgente, idC, 0, null));
                    r.catalogoFicha(id, k);
                    nuevas++;
                } else if (local.catalogo().modificadoLocal() || !local.catalogo().esDeCatalogo()) {
                    respetadas++;
                } else if (b.version > local.catalogo().version()) {
                    r.guardarFicha(deBundle(fb, idAgente, idC, local.id(), local));
                    r.catalogoFicha(local.id(), k);
                    actualizadas++;
                }
            }
        }
        if (b.relaciones != null) {
            for (RelacionBundle rb : b.relaciones) {
                Agente o = r.agentePorClave(rb.claveOrigen).orElse(null);
                Agente d = r.agentePorClave(rb.claveRel).orElse(null);
                if (o != null && d != null) {
                    r.agregarRelacionSiNoExiste(o.id(), d.id(), rb.tipoRelacion, rb.notas);
                }
            }
        }
        String extra = omitidas > 0 ? ", " + omitidas + " omitidas (cultivo no presente)" : "";
        return Resultado.ok("Sincronizado catálogo v" + b.version + ":\n  " + nuevas + " nuevas, " + actualizadas
                + " actualizadas, " + respetadas + " respetadas" + extra + " (fichas por cultivo).");
    }

    /** Alta o actualización de la base del agente (no depende del cultivo) y de sus fotos; devuelve su id. */
    private static int agenteBase(FitoRepositorio r, AgenteBundle ab, int version) throws java.sql.SQLException {
        Agente local = r.agentePorClave(ab.claveCatalogo).orElse(null);
        Catalogo k = new Catalogo(ab.claveCatalogo, Catalogo.SICRA, version, false);
        if (local == null) {
            int id = r.guardarAgente(deBundle(ab, 0));
            r.catalogoAgente(id, k);
            for (FotoBundle fb : lista(ab.fotos)) {
                int idFoto = r.agregarFoto(id, fb.etiqueta, Base64.getDecoder().decode(fb.imagenB64), fb.orden);
                r.catalogoFoto(idFoto, new Catalogo(fb.claveFoto, Catalogo.SICRA, version, false));
            }
            return id;
        }
        if (local.catalogo().actualizablePor(version)) {
            r.guardarAgente(deBundle(ab, local.id()));
            r.catalogoAgente(local.id(), k);
        }
        Map<String, Foto> locales = new HashMap<>();
        for (Foto ft : r.fotos(local.id())) {
            if (ft.catalogo().clave() != null) {
                locales.put(ft.catalogo().clave(), ft);
            }
        }
        for (FotoBundle fb : lista(ab.fotos)) {
            Foto ex = locales.get(fb.claveFoto);
            byte[] bytes = Base64.getDecoder().decode(fb.imagenB64);
            Catalogo kf = new Catalogo(fb.claveFoto, Catalogo.SICRA, version, false);
            if (ex == null) {
                int idFoto = r.agregarFoto(local.id(), fb.etiqueta, bytes, fb.orden);
                r.catalogoFoto(idFoto, kf);
            } else if (ex.catalogo().esDeCatalogo() && version > ex.catalogo().version()) {
                r.imagenFoto(ex.id(), bytes);
                r.catalogoFoto(ex.id(), kf);
            }
        }
        return local.id();
    }

    private static <T> List<T> lista(List<T> l) {
        return l == null ? List.of() : l;
    }

    private static Agente deBundle(AgenteBundle ab, int id) {
        return new Agente(id, ab.nombreComun, ab.nombreCientifico, ab.autor, TipoAgente.de(ab.tipoAgente), ab.subtipo,
                ab.ordenTax, ab.familiaTax, ab.agenteCausal, ab.esVector, ab.morfologia, ab.biologiaCiclo, true,
                Catalogo.NUEVO);
    }

    /** La ficha del paquete; al actualizar conserva la versión y la revisión de la local. */
    private static Ficha deBundle(FichaBundle fb, int idAgente, int idCultivo, int idFicha, Ficha local) {
        List<Umbral> u = new ArrayList<>();
        for (UmbralBundle ub : lista(fb.umbrales)) {
            u.add(new Umbral(null, null, ub.umbralOperador, ub.umbralValor, ub.umbralTexto, ub.notas));
        }
        List<Control> c = new ArrayList<>();
        for (ControlBundle cb : lista(fb.controles)) {
            c.add(new Control(cb.ingredienteActivo, cb.sistemaGrupo, cb.codigoGrupo, cb.dosis, cb.momento, null,
                    cb.phiDias, cb.reentradaHoras, cb.notas));
        }
        List<Predisposicion> p = new ArrayList<>();
        for (PredispBundle pb : lista(fb.predisposiciones)) {
            p.add(new Predisposicion(pb.factor, pb.nivel, pb.notas));
        }
        return new Ficha(idFicha, idAgente, idCultivo, fb.cultivoNombre, fb.estatusZona, fb.potencialDano,
                fb.potencialDanoNota, fb.unidadMonitoreo, "VALIDADA", "IA", local == null ? "" : local.autorFicha(),
                fb.danoSintomas, fb.condicionesFavorables, fb.monitoreoMetodo, fb.manejoCultural, fb.manejoBiologico,
                fb.manejoEtologicoFisico, fb.manejoGenetico, fb.manejoResistencia, fb.relacionNutricional,
                fb.referencias, fb.notasLocales, local == null ? 1 : local.version(),
                local == null ? null : local.fechaRevision(), Catalogo.NUEVO, u, c, p)
                .conHijos(u.stream().filter(x -> !x.vacio()).toList(), c.stream().filter(x -> !x.vacio()).toList(),
                        p.stream().filter(x -> !x.vacio()).toList());
    }

    private static FichaBundle aBundle(Ficha f) {
        FichaBundle fb = new FichaBundle();
        fb.cultivoNombre = f.cultivo();
        fb.estatusZona = oNull(f.estatusZona());
        fb.danoSintomas = oNull(f.danoSintomas());
        fb.condicionesFavorables = oNull(f.condicionesFavorables());
        fb.monitoreoMetodo = oNull(f.monitoreoMetodo());
        fb.unidadMonitoreo = oNull(f.unidadMonitoreo());
        fb.potencialDano = oNull(f.potencialDano());
        fb.potencialDanoNota = oNull(f.potencialDanoNota());
        fb.manejoCultural = oNull(f.manejoCultural());
        fb.manejoBiologico = oNull(f.manejoBiologico());
        fb.manejoEtologicoFisico = oNull(f.manejoEtologicoFisico());
        fb.manejoGenetico = oNull(f.manejoGenetico());
        fb.manejoResistencia = oNull(f.manejoResistencia());
        fb.relacionNutricional = oNull(f.relacionNutricional());
        fb.referencias = oNull(f.referencias());
        fb.notasLocales = oNull(f.notasLocales());
        for (Umbral u : f.umbrales()) {
            UmbralBundle ub = new UmbralBundle();
            ub.umbralTexto = oNull(u.texto());
            ub.umbralValor = u.valor();
            ub.umbralOperador = oNull(u.operador());
            ub.notas = oNull(u.notas());
            fb.umbrales.add(ub);
        }
        for (Control c : f.controles()) {
            ControlBundle cb = new ControlBundle();
            cb.ingredienteActivo = c.ingrediente();
            cb.sistemaGrupo = oNull(c.sistema());
            cb.codigoGrupo = oNull(c.codigo());
            cb.dosis = oNull(c.dosis());
            cb.momento = oNull(c.momento());
            cb.phiDias = c.phiDias();
            cb.reentradaHoras = c.reentradaHoras();
            cb.notas = oNull(c.notas());
            fb.controles.add(cb);
        }
        for (Predisposicion p : f.predisposiciones()) {
            PredispBundle pb = new PredispBundle();
            pb.factor = p.factor();
            pb.nivel = p.nivel();
            pb.notas = oNull(p.notas());
            fb.predisposiciones.add(pb);
        }
        return fb;
    }

    // ================================================================= utilidades

    static String slug(String s) {
        if (s == null) {
            return "x";
        }
        String n = Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        n = n.toLowerCase().replaceAll("[^a-z0-9]+", "-").replaceAll("(^-|-$)", "");
        return n.isEmpty() ? "x" : n;
    }

    static String sha256b64(String s) {
        try {
            return Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-256")
                    .digest(s.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            return "";
        }
    }

    /** Acepta .json o .json.gz (gzip empieza con 1f 8b). */
    static byte[] descomprimirSiGz(byte[] d) throws IOException {
        if (d == null || d.length < 2 || (d[0] & 0xFF) != 0x1f || (d[1] & 0xFF) != 0x8b) {
            return d;
        }
        try (GZIPInputStream in = new GZIPInputStream(new ByteArrayInputStream(d))) {
            return in.readAllBytes();
        }
    }
}
