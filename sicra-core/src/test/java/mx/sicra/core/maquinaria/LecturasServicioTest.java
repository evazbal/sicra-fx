package mx.sicra.core.maquinaria;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import mx.sicra.core.servicio.ErrorNegocio;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Reglas de lecturas ({@link SerieLecturas}) y {@link LecturasServicio} con repositorios en memoria. */
class LecturasServicioTest {

    static final LocalDate HOY = MaquinariaServicioTest.HOY;   // 22/12/2026

    static class Falso implements LecturasRepositorio {
        final List<Lectura> lecturas = new ArrayList<>();
        int siguiente = 500, guardados;

        public Map<Integer, List<Lectura>> lecturasDeEmpresa(int e) {
            Map<Integer, List<Lectura>> m = new LinkedHashMap<>();
            lecturas.forEach(l -> m.computeIfAbsent(l.idMaquinaria(), k -> new ArrayList<>()).add(l));
            return m;
        }
        public List<Lectura> lecturas(int id) { return lecturas.stream().filter(l -> l.idMaquinaria() == id).toList(); }
        public Optional<Lectura> lectura(int id) { return lecturas.stream().filter(l -> l.id() == id).findFirst(); }
        public void guardar(LocalDate f, Map<Integer, Double> m) {
            guardados++;
            m.forEach((eq, v) -> {
                lecturas.removeIf(l -> l.idMaquinaria() == eq && l.fecha().equals(f));
                lecturas.add(new Lectura(++siguiente, eq, f, v));
            });
        }
        public void corregir(int id, double v) {
            lecturas.replaceAll(l -> l.id() == id ? new Lectura(id, l.idMaquinaria(), l.fecha(), v) : l);
        }
        public void borrar(int id) { lecturas.removeIf(l -> l.id() == id); }
    }

    static Lectura l(int id, int eq, LocalDate f, double v) {
        return new Lectura(id, eq, f, v);
    }

    MaquinariaServicioTest.Falso equipos;
    Falso repo;
    LecturasServicio srv;

    @BeforeEach
    void preparar() {
        equipos = new MaquinariaServicioTest.Falso();
        repo = new Falso();
        srv = new LecturasServicio(equipos, repo);
        DatosEquipo t = MaquinariaServicio.validar(MaquinariaServicioTest.tractor("T-02"), HOY);
        equipos.equipos.add(new Equipo(1, 8, t, 0, 0, 0, 0, 0, null, null));
        DatosEquipo c = new DatosEquipo("C-03", TipoEquipo.CAMION, "FORD", "F-350", 2018, UnidadUso.KM,
                EstatusEquipo.ACTIVO, null, null, null, "");
        equipos.equipos.add(new Equipo(2, 8, c, 0, 0, 0, 0, 0, null, null));
        DatosEquipo r = new DatosEquipo("R-01", TipoEquipo.IMPLEMENTO, "", "", null, UnidadUso.NINGUNO,
                EstatusEquipo.ACTIVO, null, null, null, "");
        equipos.equipos.add(new Equipo(3, 8, r, 0, 0, 0, 0, 0, null, null));
        equipos.equipos.add(new Equipo(4, 8, MaquinariaServicioTest.conEstatus(
                MaquinariaServicio.validar(MaquinariaServicioTest.tractor("10"), HOY), EstatusEquipo.BAJA),
                0, 0, 0, 0, 0, null, null));
        repo.lecturas.add(l(1, 1, LocalDate.of(2026, 12, 1), 4000));
        repo.lecturas.add(l(2, 1, LocalDate.of(2026, 12, 15), 4100));
        repo.lecturas.add(l(3, 2, LocalDate.of(2026, 12, 1), 98_500));
    }

    SerieLecturas tractor() {
        return new SerieLecturas(repo.lecturas(1));
    }

    @Test
    void retrocederOFechaFuturaNoSePuede() {
        assertTrue(tractor().revisar(HOY, 4099, UnidadUso.HORAS, HOY).error().contains("menor que la del 15/12/2026"));
        assertTrue(tractor().revisar(HOY.plusDays(1), 4200, UnidadUso.HORAS, HOY).error().contains("futura"));
        assertTrue(tractor().revisar(HOY, -1, UnidadUso.HORAS, HOY).error().contains("negativa"));
        // intercalada entre el 1 y el 15: no puede pasar a la posterior
        assertTrue(tractor().revisar(LocalDate.of(2026, 12, 10), 4101, UnidadUso.HORAS, HOY).error()
                .contains("mayor que la del 15/12/2026"));
        assertTrue(tractor().revisar(LocalDate.of(2026, 12, 10), 4050, UnidadUso.HORAS, HOY).valida());
    }

    @Test
    void horometroNoSumaMasDe24HorasPorDia() {
        // 7 días desde el 15 → máximo 168 h
        RevisionLectura ok = tractor().revisar(HOY, 4268, UnidadUso.HORAS, HOY);
        assertTrue(ok.valida());
        assertEquals(168, ok.uso(), 1e-9);
        assertEquals(24, ok.porDia(), 1e-9);
        assertTrue(tractor().revisar(HOY, 4268.5, UnidadUso.HORAS, HOY).error().contains("24 h por día"));
        // un dígito de más: 41000 en vez de 4110
        assertFalse(tractor().revisar(HOY, 41000, UnidadUso.HORAS, HOY).valida());
        // intercalada: también cuenta el tramo hasta la siguiente (del 2 al 15 = 13 días ≤ 312 h)
        assertTrue(tractor().revisar(LocalDate.of(2026, 12, 2), 4000, UnidadUso.HORAS, HOY).valida());
        // del 14 al 15 = 1 día: 4100 - 4050 = 50 h > 24 h
        assertFalse(tractor().revisar(LocalDate.of(2026, 12, 14), 4050, UnidadUso.HORAS, HOY).valida());
    }

    @Test
    void odometroAltoSoloAvisaYMismoDiaSeCorrige() {
        SerieLecturas camion = new SerieLecturas(repo.lecturas(2));
        RevisionLectura r = camion.revisar(HOY, 98_500 + 25_000, UnidadUso.KM, HOY);   // 21 días, 1,190 km/día
        assertTrue(r.valida());
        assertTrue(r.aviso().contains("km/día"));
        RevisionLectura mismo = tractor().revisar(LocalDate.of(2026, 12, 15), 4110, UnidadUso.HORAS, HOY);
        assertTrue(mismo.valida());
        assertNotNull(mismo.reemplaza());
        assertTrue(mismo.aviso().contains("se corregirá"));
        assertEquals("", tractor().revisar(LocalDate.of(2026, 12, 15), 4100, UnidadUso.HORAS, HOY).aviso());
    }

    @Test
    void guardaTodasONinguna() throws Exception {
        var e = assertThrows(ErrorNegocio.class, () -> srv.guardar(HOY, List.of(
                new LecturasServicio.Captura(1, 4150), new LecturasServicio.Captura(2, 90_000)), HOY));
        assertTrue(e.getMessage().contains("C-03: La lectura"));
        assertEquals(0, repo.guardados);
        var g = srv.guardar(HOY, List.of(new LecturasServicio.Captura(1, 4150.004),
                new LecturasServicio.Captura(2, 99_000)), HOY);
        assertEquals(2, g.size());
        assertTrue(g.get(0).nueva());
        assertFalse(srv.registrar(1, HOY, 4160, HOY).nueva());   // mismo día: corrige
        assertEquals(4160.0, tractor().ultima().orElseThrow().valor(), 1e-9);
        assertThrows(ErrorNegocio.class, () -> srv.guardar(HOY, List.of(), HOY));
    }

    @Test
    void sinMedidorODeBajaNoLlevanLecturas() throws Exception {
        assertTrue(assertThrows(ErrorNegocio.class, () -> srv.registrar(3, HOY, 5, HOY)).getMessage()
                .contains("no lleva medidor"));
        assertTrue(assertThrows(ErrorNegocio.class, () -> srv.registrar(4, HOY, 5, HOY)).getMessage()
                .contains("dado de baja"));
        assertEquals(List.of("C-03", "T-02"), srv.medibles(8).stream().map(m -> m.equipo().noEconomico()).toList());
        assertEquals(2, srv.medibles(8).get(1).serie().lecturas().size());
    }

    @Test
    void corregirSeRevisaSinSiMismaYEliminar() throws Exception {
        // la del 15 puede bajar hasta la del 1 (ella misma no cuenta como vecina)
        assertEquals(4050, srv.corregir(2, 4050, HOY).valor(), 1e-9);
        assertThrows(ErrorNegocio.class, () -> srv.corregir(2, 3999, HOY));
        assertThrows(ErrorNegocio.class, () -> srv.corregir(1, 4051, HOY));   // pasaría a la siguiente
        srv.eliminar(1);
        assertEquals(1, tractor().lecturas().size());
        assertEquals(0, tractor().usoHasta(tractor().lecturas().get(0)), 1e-9);
    }
}
