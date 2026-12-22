package mx.sicra.core.insumos.precios;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import mx.sicra.core.servicio.ErrorNegocio;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class PreciosServicioTest {

    static final LocalDate D1 = LocalDate.of(2026, 5, 1), D2 = LocalDate.of(2026, 6, 1), D3 = LocalDate.of(2026, 7, 1);

    /** Precios en memoria: {id, idInsumo, fecha, precio, usos}. */
    static class Falso implements PreciosRepositorio {
        record Fila(int id, int insumo, LocalDate fecha, double precio, int usos) {
        }
        final List<Fila> filas = new ArrayList<>();
        int siguiente = 100, propagadas;
        boolean mezcla;
        /** Simula a otro usuario que guarda esa fecha justo antes (el índice único rechaza el alta). */
        Fila intrusa;

        PrecioRegistrado reg(Fila f) {
            boolean rep = filas.stream().anyMatch(o -> o.id() != f.id() && o.insumo() == f.insumo()
                    && o.fecha().equals(f.fecha()));
            return new PrecioRegistrado(f.id(), f.fecha(), f.precio(), f.usos(), rep);
        }

        public List<InsumoConPrecio> insumos() { return List.of(); }
        public List<PrecioRegistrado> precios(int i) {
            return filas.stream().filter(f -> f.insumo() == i).map(this::reg).toList();
        }
        public Optional<PrecioRegistrado> precio(int id) {
            return filas.stream().filter(f -> f.id() == id).findFirst().map(this::reg);
        }
        public int insumoDelPrecio(int id) {
            return filas.stream().filter(f -> f.id() == id).mapToInt(Fila::insumo).findFirst().orElse(0);
        }
        public boolean esMezcla(int i) { return mezcla; }
        public Optional<PrecioRegistrado> precioEnFecha(int i, LocalDate d, int excluir) {
            return filas.stream().filter(f -> f.insumo() == i && f.fecha().equals(d) && f.id() != excluir).findFirst()
                    .map(this::reg);
        }
        public int alta(int i, LocalDate d, double p) throws java.sql.SQLException {
            if (intrusa != null) {
                filas.add(intrusa);
                throw new java.sql.SQLIntegrityConstraintViolationException("Duplicate entry", "23000", 1062);
            }
            filas.add(new Fila(++siguiente, i, d, p, 0)); return siguiente; }
        public void actualizar(int id, LocalDate d, double p) {
            filas.replaceAll(f -> f.id() == id ? new Fila(id, f.insumo(), d, p, f.usos()) : f);
        }
        public void borrar(int id) { filas.removeIf(f -> f.id() == id); }
        public int propagarAMezclas(int i) { propagadas++; return 2; }
    }

    Falso repo;
    PreciosServicio srv;

    @BeforeEach
    void preparar() {
        repo = new Falso();
        repo.filas.add(new Falso.Fila(1, 7, D1, 10.0, 3));   // en uso
        repo.filas.add(new Falso.Fila(2, 7, D2, 12.0, 0));   // libre
        srv = new PreciosServicio(repo);
    }

    @Test
    void altaNormalYReCotizaMezclas() throws Exception {
        var g = srv.alta(7, D3, 13.456789);
        assertEquals(2, g.mezclasActualizadas());
        assertEquals(13.4568, repo.precio(g.idPrecio()).orElseThrow().precio(), 1e-9);   // hasta 4 decimales
    }

    @Test
    void altaEnFechaOcupadaNoSeGuarda() {
        var e = assertThrows(ErrorNegocio.class, () -> srv.alta(7, D2, 15));
        assertTrue(e.getMessage().contains("01/06/2026"), e.getMessage());
        assertTrue(e.getMessage().contains("12.00"), e.getMessage());
        assertEquals(2, repo.filas.size());
        assertEquals(0, repo.propagadas);
    }

    @Test
    void carreraConOtroUsuarioDaElAvisoDeNegocio() {
        repo.intrusa = new Falso.Fila(50, 7, D3, 14.5, 0);
        var e = assertThrows(ErrorNegocio.class, () -> srv.alta(7, D3, 15));
        assertTrue(e.getMessage().contains("14.50"), e.getMessage());
        assertEquals(0, repo.propagadas);
    }

    @Test
    void otroErrorDeBaseSigueIgual() {
        assertFalse(PreciosServicio.esDuplicado(new java.sql.SQLException("se cayó", "08S01", 0)));
        assertTrue(PreciosServicio.esDuplicado(new java.sql.SQLException("x", new java.sql.SQLException("dup", "23000", 1062))));
    }

    @Test
    void importeYFechaObligatorios() {
        assertThrows(ErrorNegocio.class, () -> srv.alta(7, D3, 0));
        assertThrows(ErrorNegocio.class, () -> srv.alta(7, D3, -5));
        assertThrows(ErrorNegocio.class, () -> srv.alta(7, null, 5));
        assertThrows(ErrorNegocio.class, () -> srv.alta(0, D3, 5));
    }

    @Test
    void enUsoSoloCorrigeImporte() throws Exception {
        srv.corregir(1, D1, 11);
        assertEquals(11, repo.precio(1).orElseThrow().precio());
        var e = assertThrows(ErrorNegocio.class, () -> srv.corregir(1, D3, 11));
        assertTrue(e.getMessage().contains("3 registros"), e.getMessage());
        assertEquals(D1, repo.precio(1).orElseThrow().fecha());
    }

    @Test
    void sinUsoCambiaFechaPeroNoAUnaOcupada() throws Exception {
        assertThrows(ErrorNegocio.class, () -> srv.corregir(2, D1, 12));
        srv.corregir(2, D3, 12);
        assertEquals(D3, repo.precio(2).orElseThrow().fecha());
    }

    @Test
    void borrarSoloSinUso() throws Exception {
        assertThrows(ErrorNegocio.class, () -> srv.borrar(1));
        assertEquals(2, srv.borrar(2));
        assertFalse(repo.precio(2).isPresent());
    }

    @Test
    void mezclaNoSeCapturaAMano() {
        repo.mezcla = true;
        assertThrows(ErrorNegocio.class, () -> srv.alta(7, D3, 5));
        assertThrows(ErrorNegocio.class, () -> srv.corregir(2, D2, 5));
        assertThrows(ErrorNegocio.class, () -> srv.borrar(2));
    }

    @Test
    void repetidoExistenteSePuedeCorregirOBorrar() throws Exception {
        repo.filas.add(new Falso.Fila(3, 7, D2, 20.0, 0));   // repetido de la fila 2
        assertTrue(repo.precio(3).orElseThrow().repetido());
        srv.corregir(3, D2, 21);   // misma fecha: se permite corregir el importe
        srv.borrar(3);
        assertFalse(repo.precio(2).orElseThrow().repetido());
    }
}
