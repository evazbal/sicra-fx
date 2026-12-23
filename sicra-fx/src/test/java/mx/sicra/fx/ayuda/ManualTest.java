package mx.sicra.fx.ayuda;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ManualTest {

    private static final Map<String, String> ARCHIVOS = Map.of(
            "manifiesto.tsv", "# id\ttitulo\tgrupo\torden\tarchivo\tkeywords\n"
                    + "Lotes\tLotes\tProducción\t1\tLotes.html\tpredio,melga\n"
                    + "Insumos\tCatálogo de insumos\tAlmacén\t2\tInsumos.html\tprecios\n"
                    + "Roto\tSin archivo\tAlmacén\t3\tNo.html\t\n"
                    + "corta\n",
            "Lotes.html", "<html><head><style>h1{color:red}</style></head><body><h1>Lotes</h1>"
                    + "<p>La inducción floral &amp; la siembra.</p></body></html>",
            "Insumos.html", "<html><body><p>Fertilizantes y fitosanitarios</p></body></html>");

    private static Manual manual() throws Exception {
        return Manual.cargar(n -> {
            String s = ARCHIVOS.get(n);
            return s == null ? null : (InputStream) new ByteArrayInputStream(s.getBytes(StandardCharsets.UTF_8));
        });
    }

    @Test
    void leeElIndiceEnOrdenYSaltaLineasMalas() throws Exception {
        Manual m = manual();
        assertEquals(List.of("Lotes", "Insumos", "Roto"), m.temas().stream().map(Manual.Tema::id).toList());
        assertEquals("La", m.tema("Lotes").texto().split(" ")[1]);
        assertTrue(m.html(m.tema("Roto")).contains("Contenido no encontrado"));
        assertNull(m.tema("Nada"));
    }

    @Test
    void buscaEnTituloPalabrasYTextoSinAcentos() throws Exception {
        Manual m = manual();
        assertEquals(List.of("Producción", "Almacén"), List.copyOf(m.buscar("").keySet()));
        assertEquals("Lotes", m.buscar("induccion siembra").get("Producción").get(0).id());
        assertEquals("Insumos", m.buscar("CATALOGO").get("Almacén").get(0).id());
        assertEquals("Lotes", m.buscar("melga").get("Producción").get(0).id());
        assertTrue(m.buscar("color red").isEmpty(), "el CSS no cuenta como texto");
        assertTrue(m.buscar("induccion precios").isEmpty(), "todas las palabras en el mismo tema");
    }

    @Test
    void sinIndiceQuedaVacio() throws Exception {
        assertTrue(Manual.cargar(n -> null).temas().isEmpty());
    }
}
