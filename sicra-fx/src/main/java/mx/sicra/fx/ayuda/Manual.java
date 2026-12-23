package mx.sicra.fx.ayuda;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import mx.sicra.fx.componentes.Textos;

/**
 * El Manual de Uso embebido (sin JavaFX: se prueba sin pantalla). Lee el índice que genera
 * {@code src/manual/build_manual.py} ({@code manifiesto.tsv}: id, título, grupo, orden, archivo, palabras clave) y el
 * HTML de cada tema, y busca por título, palabras clave y TEXTO del tema.
 */
public final class Manual {

    /** Un tema del manual. {@code texto} es el contenido sin etiquetas, para buscar. */
    public record Tema(String id, String titulo, String grupo, String archivo, String palabras, String texto) {
    }

    private final List<Tema> temas;
    private final Function<String, InputStream> recurso;

    private Manual(List<Tema> temas, Function<String, InputStream> recurso) {
        this.temas = List.copyOf(temas);
        this.recurso = recurso;
    }

    /**
     * @param recurso abre un archivo del manual por nombre ({@code manifiesto.tsv}, {@code Lotes.html}); null si no
     *                existe
     */
    public static Manual cargar(Function<String, InputStream> recurso) throws IOException {
        List<Tema> temas = new ArrayList<>();
        try (InputStream is = recurso.apply("manifiesto.tsv")) {
            if (is == null) {
                return new Manual(temas, recurso);
            }
            BufferedReader br = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8));
            String linea;
            while ((linea = br.readLine()) != null) {
                if (linea.isBlank() || linea.startsWith("#")) {
                    continue;
                }
                String[] c = linea.split("\t", -1);
                if (c.length < 5) {
                    continue;
                }
                String archivo = c[4];
                temas.add(new Tema(c[0], c[1], c[2], archivo, c.length > 5 ? c[5] : "",
                        textoPlano(leer(recurso, archivo))));
            }
        }
        return new Manual(temas, recurso);
    }

    public List<Tema> temas() {
        return temas;
    }

    public Tema tema(String id) {
        for (Tema t : temas) {
            if (t.id().equals(id)) {
                return t;
            }
        }
        return null;
    }

    /** HTML del tema (o un aviso en HTML si no se encontró). */
    public String html(Tema t) {
        String h = leer(recurso, t.archivo());
        return h != null ? h : "<html><body><p>Contenido no encontrado: " + t.archivo() + "</p></body></html>";
    }

    /**
     * Temas por grupo (en el orden del manual) que contienen TODAS las palabras buscadas, sin acentos, en el título,
     * las palabras clave o el texto. Búsqueda vacía = todos.
     */
    public Map<String, List<Tema>> buscar(String buscado) {
        Map<String, List<Tema>> grupos = new LinkedHashMap<>();
        for (Tema t : temas) {
            if (Textos.coincide(t.titulo() + " " + t.palabras() + " " + t.texto(), buscado)) {
                grupos.computeIfAbsent(t.grupo(), g -> new ArrayList<>()).add(t);
            }
        }
        return grupos;
    }

    private static String leer(Function<String, InputStream> recurso, String archivo) {
        try (InputStream is = recurso.apply(archivo)) {
            return is == null ? null : new String(is.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            return null;
        }
    }

    /** Texto sin estilos, etiquetas ni entidades. */
    static String textoPlano(String html) {
        if (html == null) {
            return "";
        }
        return html.replaceAll("(?is)<style.*?</style>", " ")
                .replaceAll("(?s)<[^>]*>", " ")
                .replace("&nbsp;", " ").replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"")
                .replace("&amp;", "&")
                .replaceAll("\\s+", " ").trim();
    }
}
