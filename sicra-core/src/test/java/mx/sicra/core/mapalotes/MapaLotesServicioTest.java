package mx.sicra.core.mapalotes;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import mx.sicra.core.servicio.ErrorNegocio;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Reglas de {@link MapaLotesServicio} con un repositorio en memoria. */
class MapaLotesServicioTest {

    final Map<Integer, LoteEnMapa> lotes = new LinkedHashMap<>();
    final List<Integer> auditados = new ArrayList<>();
    int guardados;
    String llaveGuardada;
    static final String URL = "https://mosaicos.ejemplo/{z}/{y}/{x}";
    MapaLotesServicio s;

    @BeforeEach
    void preparar() {
        lotes.put(1, new LoteEnMapa(1, 10, "EL PALMAR", "LOTE 1", "2026-A", 1, "Piña", 18.1234567, -95.7654321, 4.5, 270000, true));
        lotes.put(2, new LoteEnMapa(2, 10, "EL PALMAR", "LOTE 2", "2026-A", 2, "Maíz", null, null, 0, 0, false));
        guardados = 0;
        s = new MapaLotesServicio(new MapaLotesRepositorio() {
            public List<LoteEnMapa> listar(int idEmpresa) { return List.copyOf(lotes.values()); }
            public Optional<LoteEnMapa> buscarActivo(int id) { return Optional.ofNullable(lotes.get(id)); }
            public void fijarUbicacion(int id, double lat, double lon) {
                guardados++;
                lotes.put(id, lotes.get(id).conUbicacion(lat, lon));
            }
            public Optional<String[]> satelite() { return Optional.of(new String[]{URL, llaveGuardada}); }
            public void guardarLlaveSatelite(String cifrada) { llaveGuardada = cifrada; }
        }).alGuardar(l -> auditados.add(l.idLote()));
    }

    @Test
    void ubicaUnLoteSinUbicacionYAvisaParaAuditar() throws Exception {
        LoteEnMapa l = s.fijarUbicacion(2, 18.12345678912, -95.5);
        assertTrue(l.ubicado());
        assertEquals(18.1234568, l.latitud());          // 7 decimales, como la columna
        assertEquals(-95.5, l.longitud());
        assertEquals(List.of(2), auditados);
        assertEquals(l, lotes.get(2));
    }

    @Test
    void moverAlMismoPuntoNoGuardaNiAudita() throws Exception {
        s.fijarUbicacion(1, 18.12345671, -95.76543209);  // redondea a lo mismo
        assertEquals(0, guardados);
        assertTrue(auditados.isEmpty());
    }

    @Test
    void rangosInvalidos() {
        assertEquals("La latitud debe estar entre −90 y 90 grados.",
                assertThrows(ErrorNegocio.class, () -> s.fijarUbicacion(2, 91, 0)).getMessage());
        assertEquals("La longitud debe estar entre −180 y 180 grados.",
                assertThrows(ErrorNegocio.class, () -> s.fijarUbicacion(2, 0, -180.5)).getMessage());
        assertThrows(ErrorNegocio.class, () -> s.fijarUbicacion(2, Double.NaN, 0));
        assertEquals(0, guardados);
    }

    @Test
    void loteInactivoONoExistente() {
        assertEquals("El lote ya no existe o ya no está activo; actualice el mapa.",
                assertThrows(ErrorNegocio.class, () -> s.fijarUbicacion(99, 18, -95)).getMessage());
        assertTrue(auditados.isEmpty());
    }

    @Test
    void etiquetasComoLaMovil() {
        LoteEnMapa l = lotes.get(1);
        assertEquals("LOTE 1 (2026-A)", l.etiqueta());
        assertEquals("EL PALMAR | LOTE 1 (2026-A)", l.nombreCompleto());
        assertTrue(l.ubicado());
        assertFalse(lotes.get(2).ubicado());
    }

    @Test
    void sinLlaveNoHaySatelite() throws Exception {
        ConfigSatelite c = s.satelite();
        assertFalse(c.disponible());
        assertEquals(URL, c.urlMosaicos());
    }

    @Test
    void llaveSeGuardaCifradaYSeLeeDescifrada() throws Exception {
        String llave = "AAPTxy31TestLlave_ArcGIS-0123456789.abc";
        assertTrue(s.guardarLlaveSatelite("  " + llave + "\n"));
        assertFalse(llaveGuardada.contains(llave));               // en la BD va cifrada
        ConfigSatelite c = s.satelite();
        assertTrue(c.disponible());
        assertEquals(llave, c.llave());
        assertEquals(URL + "?token=" + llave, c.urlConLlave());
        assertFalse(c.toString().contains(llave));                // nunca en bitácoras
        assertFalse(s.guardarLlaveSatelite(" "));                 // vacía = quitarla
        assertFalse(s.satelite().disponible());
    }

    @Test
    void llaveInvalidaOdañada() throws Exception {
        assertThrows(ErrorNegocio.class, () -> s.guardarLlaveSatelite("corta"));
        assertThrows(ErrorNegocio.class, () -> s.guardarLlaveSatelite("tiene espacios en medio de la llave"));
        llaveGuardada = "esto-no-es-un-cifrado";
        assertFalse(s.satelite().disponible());                   // dañada: como si no hubiera
    }
}
