package mx.sicra.core.fitosanitario;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.List;
import javax.imageio.ImageIO;
import mx.sicra.core.servicio.ErrorNegocio;
import org.junit.jupiter.api.Test;

class ReglasFitoTest {

    static Agente agente(int id, String nombre) {
        return new Agente(id, nombre, "", "", TipoAgente.PLAGA, "", "", "", "", false, "", "", true, null);
    }

    static Ficha ficha(List<Umbral> u, List<Control> c, List<Predisposicion> p) {
        return Ficha.vacia(0, 1, "PIÑA").conHijos(u, c, p);
    }

    @Test
    void tipoDaSistemaYRotulos() {
        assertEquals("IRAC", TipoAgente.PLAGA.sistema());
        assertEquals("FRAC", TipoAgente.ENFERMEDAD.sistema());
        assertEquals("HRAC", TipoAgente.MALEZA.sistema());
        assertEquals(TipoAgente.PLAGA, TipoAgente.de(null));
        assertEquals(TipoAgente.MALEZA, TipoAgente.de("maleza"));
        assertEquals("Signos del patógeno", TipoAgente.ENFERMEDAD.rotuloMorfologia());
        assertEquals("Competencia por nutrientes", TipoAgente.MALEZA.rotuloNutricional());
    }

    @Test
    void depurarQuitaRenglonesQueNoCuentan() {
        CapturaFito c = new CapturaFito(agente(7, "Cochinilla"), ficha(
                List.of(new Umbral(null, "", "", null, " ", ""), new Umbral(null, "", ">=", 5.0, "", "")),
                List.of(new Control("", "IRAC", "4A", "", "", null, null, null, ""),
                        new Control("Imidacloprid", "IRAC", "4A", "", "", null, 14, 12, "")),
                List.of(new Predisposicion(" ", "", ""), new Predisposicion("N_ALTO", "", ""))),
                List.of(new Relacion(7, "yo mismo", "", ""), new Relacion(0, "", "", ""),
                        new Relacion(9, "Hormiga", "FACILITADOR", "")));
        CapturaFito d = ReglasFito.depurar(c);
        assertEquals(1, d.ficha().umbrales().size());
        assertEquals(1, d.ficha().controles().size());
        assertEquals(1, d.ficha().predisposiciones().size());
        assertEquals("MEDIO", d.ficha().predisposiciones().get(0).nivel(), "nivel por omisión");
        assertEquals(List.of(9), d.relaciones().stream().map(Relacion::idAgenteRel).toList());
        assertEquals("VECTOR_DE", new Relacion(9, "", null, "").tipo(), "tipo por omisión");
    }

    @Test
    void validarDaMensajesClaros() {
        Ficha vacia = ficha(List.of(), List.of(), List.of());
        assertThrows(ErrorNegocio.class, () -> ReglasFito.validar(new CapturaFito(agente(0, " "), vacia, List.of())));
        ErrorNegocio e = assertThrows(ErrorNegocio.class, () -> ReglasFito.validar(new CapturaFito(agente(0, "A"),
                ficha(List.of(), List.of(), List.of(new Predisposicion("K_BAJO", "ALTO", ""),
                        new Predisposicion("K_BAJO", "BAJO", ""))), List.of())));
        assertTrue(e.getMessage().contains("repetido"));
        assertThrows(ErrorNegocio.class, () -> ReglasFito.validar(new CapturaFito(agente(0, "A"), vacia,
                List.of(new Relacion(3, "B", "ANTAGONISTA", ""), new Relacion(3, "B", "ANTAGONISTA", "x")))));
        assertThrows(ErrorNegocio.class, () -> ReglasFito.validar(new CapturaFito(agente(0, "A"),
                ficha(List.of(new Umbral(null, "", "=>", 1.0, "", "")), List.of(), List.of()), List.of())));
        assertThrows(ErrorNegocio.class, () -> ReglasFito.validar(new CapturaFito(agente(0, "A"),
                ficha(List.of(), List.of(new Control("X", "", "", "", "", null, -1, null, "")), List.of()),
                List.of())));
        // la misma relación con otro tipo sí se vale
        ReglasFito.validar(new CapturaFito(agente(0, "A"), vacia,
                List.of(new Relacion(3, "B", "ANTAGONISTA", ""), new Relacion(3, "B", "FACILITADOR", ""))));
    }

    @Test
    void umbralSeComparaATresDecimales() {
        Umbral a = new Umbral(null, "", ">=", 1.23449, "", "");
        Umbral b = new Umbral(null, "otra etiqueta", ">=", 1.2345, "", "");
        assertEquals(1.234, a.valor());
        assertFalse(a.mismo(b));
        assertTrue(new Umbral(4, "x", "", 2.0005, "", "").mismo(new Umbral(4, "y", "", 2.001, "", "")));
    }

    @Test
    void fichaNuevaSinNadaNoTieneContenido() {
        Ficha f = Ficha.vacia(5, 1, "PIÑA");
        assertFalse(f.tieneContenido());
        assertTrue(f.conHijos(List.of(new Umbral(null, "", "", null, "1 por planta", "")), List.of(), List.of())
                .tieneContenido());
    }

    @Test
    void fotoSeReduceA1600EnJpeg() throws Exception {
        BufferedImage img = new BufferedImage(3200, 1000, BufferedImage.TYPE_INT_ARGB);
        ByteArrayOutputStream png = new ByteArrayOutputStream();
        ImageIO.write(img, "png", png);
        byte[] jpg = ReglasFito.fotoParaGuardar(png.toByteArray());
        BufferedImage r = ImageIO.read(new ByteArrayInputStream(jpg));
        assertEquals(1600, r.getWidth());
        assertEquals(500, r.getHeight());
        assertEquals((byte) 0xFF, jpg[0]);
        assertEquals((byte) 0xD8, jpg[1]);
        assertThrows(ErrorNegocio.class, () -> ReglasFito.fotoParaGuardar("no soy imagen".getBytes()));
    }
}
