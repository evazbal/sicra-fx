package mx.sicra.core.maquinaria;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;

/** Semáforo de un plan (fuente única). */
class MotorMantenimientoTest {

    static final LocalDate HOY = LocalDate.of(2026, 12, 22);

    @Test
    void calendarioVerdeAmarilloRojoYHoy() {
        CriterioMtto c = new CriterioMtto(null, 6, null, 15);
        assertEquals(Semaforo.VERDE, MotorMantenimiento.evaluar(c, LocalDate.of(2026, 10, 1), null, null,
                UnidadUso.NINGUNO, HOY).semaforo());
        EstadoPlan a = MotorMantenimiento.evaluar(c, LocalDate.of(2026, 7, 1), null, null, UnidadUso.NINGUNO, HOY);
        assertEquals(Semaforo.AMARILLO, a.semaforo());          // vence 01/01/2027: 10 días ≤ 15
        assertEquals("Vence en 10 días", a.detalle());
        assertEquals(LocalDate.of(2027, 1, 1), a.proximaFecha());
        assertEquals("Vence hoy", MotorMantenimiento.evaluar(c, LocalDate.of(2026, 6, 22), null, null,
                UnidadUso.NINGUNO, HOY).detalle());
        EstadoPlan r = MotorMantenimiento.evaluar(c, LocalDate.of(2026, 6, 1), null, null, UnidadUso.NINGUNO, HOY);
        assertEquals(Semaforo.ROJO, r.semaforo());
        assertEquals("Vencido hace 21 días", r.detalle());
    }

    @Test
    void usoYLoQueOcurraPrimero() {
        CriterioMtto c = new CriterioMtto(250.0, 6, 25.0, 15);
        // calendario al día (faltan ~5 meses) pero por uso faltan 20 h ≤ 25 → amarillo
        EstadoPlan e = MotorMantenimiento.evaluar(c, LocalDate.of(2026, 11, 1), 4000.0, 4230.0, UnidadUso.HORAS, HOY);
        assertEquals(Semaforo.AMARILLO, e.semaforo());
        assertTrue(e.detalle().endsWith("Faltan 20 h"), e.detalle());
        assertEquals(4250.0, e.proximaLectura(), 1e-9);
        // 10 h de más → rojo
        EstadoPlan r = MotorMantenimiento.evaluar(c, LocalDate.of(2026, 11, 1), 4000.0, 4260.0, UnidadUso.HORAS, HOY);
        assertEquals(Semaforo.ROJO, r.semaforo());
        assertTrue(r.detalle().contains("Vencido por uso: 10 h de más"));
    }

    @Test
    void sinDatosDiceQueFalta() {
        CriterioMtto c = new CriterioMtto(250.0, null, null, null);
        EstadoPlan e = MotorMantenimiento.evaluar(c, LocalDate.of(2026, 11, 1), 4000.0, null, UnidadUso.HORAS, HOY);
        assertEquals(Semaforo.SIN_DATOS, e.semaforo());
        assertTrue(e.detalle().contains("Sin lecturas"));
        assertTrue(MotorMantenimiento.evaluar(new CriterioMtto(null, 6, null, null), null, null, null,
                UnidadUso.NINGUNO, HOY).detalle().contains("fecha o la lectura base"));
    }
}
