package mx.sicra.fx.maquinaria;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.util.List;
import mx.sicra.core.maquinaria.EstatusEquipo;
import mx.sicra.core.maquinaria.Lectura;
import mx.sicra.core.maquinaria.LecturasServicio.EquipoMedible;
import mx.sicra.core.maquinaria.SerieLecturas;
import mx.sicra.core.maquinaria.UnidadUso;
import org.junit.jupiter.api.Test;

/** Captura de lecturas por fecha, sin pantalla. */
class CapturaLecturasTest {

    static final LocalDate HOY = LocalDate.of(2026, 12, 22);

    CapturaLecturas captura() {
        CapturaLecturas c = new CapturaLecturas(() -> HOY);
        c.cargar(List.of(
                new EquipoMedible(MaquinariaModeloTest.equipo(1, "T-02", UnidadUso.HORAS, EstatusEquipo.ACTIVO, 2),
                        new SerieLecturas(List.of(new Lectura(1, 1, LocalDate.of(2026, 12, 1), 4000),
                                new Lectura(2, 1, LocalDate.of(2026, 12, 15), 4100)))),
                new EquipoMedible(MaquinariaModeloTest.equipo(2, "C-03", UnidadUso.KM, EstatusEquipo.ACTIVO, 0),
                        SerieLecturas.vacia())));
        return c;
    }

    @Test
    void vaciaNoSeGuardaYSoloLasCapturadasCuentan() {
        CapturaLecturas c = captura();
        assertFalse(c.guardable());
        FilaCaptura t = c.filas().get(0);
        assertEquals(4100, t.anteriorProperty().get().valor(), 1e-9);
        t.nuevaProperty().set(4150);
        assertTrue(c.guardable());
        assertEquals(1, c.capturas().size());
        assertEquals(50, t.revisionProperty().get().uso(), 1e-9);
        assertNull(c.filas().get(1).revisionProperty().get());
    }

    @Test
    void unErrorBloqueaGuardarYCambiarLaFechaRevisaDeNuevo() {
        CapturaLecturas c = captura();
        FilaCaptura t = c.filas().get(0);
        t.nuevaProperty().set(4120);
        c.fechaProperty().set(LocalDate.of(2026, 12, 16));   // 1 día después del 15: 20 h, bien
        assertTrue(c.guardable());
        t.nuevaProperty().set(4130);                           // 30 h en un día
        assertEquals(1, c.conErrorProperty().get());
        assertFalse(c.guardable());
        c.fechaProperty().set(HOY);                            // 7 días: 30 h, bien
        assertEquals(0, c.conErrorProperty().get());
        c.fechaProperty().set(LocalDate.of(2026, 12, 15));     // ya registrada: se corregiría
        assertTrue(t.revisionProperty().get().aviso().contains("se corregirá"));
        assertEquals(4100, t.mismoDiaProperty().get().valor(), 1e-9);
        c.limpiar();
        assertEquals(0, c.capturadasProperty().get());
    }
}
