package mx.sicra.fx.maquinaria;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.util.List;
import mx.sicra.core.maquinaria.AplicaA;
import mx.sicra.core.maquinaria.CriterioMtto;
import mx.sicra.core.maquinaria.DatosPlan;
import mx.sicra.core.maquinaria.DatosServicio;
import mx.sicra.core.maquinaria.EstatusEquipo;
import mx.sicra.core.maquinaria.Lectura;
import mx.sicra.core.maquinaria.PlanMtto;
import mx.sicra.core.maquinaria.SerieLecturas;
import mx.sicra.core.maquinaria.ServicioMtto;
import mx.sicra.core.maquinaria.UnidadUso;
import org.junit.jupiter.api.Test;

/** Plan de un equipo y criterio de perfil, sin pantalla. */
class FormularioPlanTest {

    static final LocalDate HOY = CapturaLecturasTest.HOY;
    static final ServicioMtto ACEITE = new ServicioMtto(1, new DatosServicio("Cambio de aceite", "", AplicaA.TODOS),
            true, 0, 0, 0);
    static final ServicioMtto FILTRO = new ServicioMtto(2, new DatosServicio("Filtro de aire", "", AplicaA.TODOS),
            true, 0, 0, 0);

    FormularioPlan formulario(UnidadUso u) {
        FormularioPlan f = new FormularioPlan(() -> HOY);
        f.equipoProperty().set(MaquinariaModeloTest.equipo(1, "T-02", u, EstatusEquipo.ACTIVO, 2));
        f.serieProperty().set(new SerieLecturas(List.of(new Lectura(1, 1, LocalDate.of(2026, 12, 1), 4000),
                new Lectura(2, 1, LocalDate.of(2026, 12, 15), 4100))));
        f.cargar(null, null);
        return f;
    }

    @Test
    void altaPideServicioCriterioYLecturaBase() {
        FormularioPlan f = formulario(UnidadUso.HORAS);
        assertEquals("", f.mensajeProperty().get());           // nada capturado: sin regaños
        assertEquals(HOY, f.fechaBaseProperty().get());         // la base se propone hoy
        f.servicioProperty().set(ACEITE);
        assertTrue(f.mensajeProperty().get().startsWith("Defina cada cuánto"));
        f.criterio().usoProperty().set("250");
        assertTrue(f.mensajeProperty().get().contains("lectura base"), f.mensajeProperty().get());
        f.lecturaBaseProperty().set("4050");                    // retrocede contra la del 15/12
        assertTrue(f.mensajeProperty().get().startsWith("Lectura base:"));
        f.lecturaBaseProperty().set("4150");
        assertEquals("", f.mensajeProperty().get());
        assertTrue(f.cambiadoProperty().get());
        DatosPlan d = f.datos().orElseThrow();
        assertEquals(250.0, d.criterio().intervaloUso(), 1e-9);
        assertEquals(4150.0, d.lecturaBase(), 1e-9);
        f.criterio().margenUsoProperty().set("300");            // aviso mayor que el intervalo
        assertFalse(f.mensajeProperty().get().isEmpty());
        assertTrue(f.datos().isEmpty());
    }

    @Test
    void servicioRepetidoYEdicionSinCambios() {
        FormularioPlan f = formulario(UnidadUso.HORAS);
        PlanMtto p = new PlanMtto(7, 1, new DatosPlan(1, new CriterioMtto(null, 6, null, 15),
                LocalDate.of(2026, 7, 1), null, true), "Cambio de aceite", true, 3);
        f.existentes().setAll(p);
        f.servicioProperty().set(ACEITE);
        f.criterio().mesesProperty().set("6");
        assertTrue(f.mensajeProperty().get().contains("ya tiene un plan"));
        f.servicioProperty().set(FILTRO);
        assertEquals("", f.mensajeProperty().get());
        f.cargar(p, ACEITE);                                    // edición: es el suyo
        assertEquals("", f.mensajeProperty().get());
        assertFalse(f.cambiadoProperty().get());
        f.fechaBaseProperty().set(null);                        // con servicios hechos, la base es opcional
        assertEquals("", f.mensajeProperty().get());
        assertTrue(f.cambiadoProperty().get());
        f.fechaBaseProperty().set(HOY.plusDays(1));
        assertTrue(f.mensajeProperty().get().contains("futura"));
    }

    @Test
    void sinMedidorNoAdmiteUsoNiGuardaLectura() {
        FormularioPlan f = formulario(UnidadUso.NINGUNO);
        f.servicioProperty().set(FILTRO);
        f.criterio().usoProperty().set("50");
        assertTrue(f.mensajeProperty().get().contains("no tiene medidor"), f.mensajeProperty().get());
        f.criterio().usoProperty().set("");
        f.criterio().mesesProperty().set("3");
        f.lecturaBaseProperty().set("99");                      // campo deshabilitado: se ignora
        assertNull(f.datos().orElseThrow().lecturaBase());
    }

    @Test
    void criterioDePerfilAdmiteUsoYAvisa() {
        FormularioCriterio c = new FormularioCriterio();
        assertEquals("", c.mensajeProperty().get());
        c.margenDiasProperty().set("10");
        assertFalse(c.mensajeProperty().get().isEmpty());       // margen de días sin meses
        c.mesesProperty().set("6");
        c.usoProperty().set("250");
        assertEquals("", c.mensajeProperty().get());
        assertEquals("Cada 250 h/km o 6 meses", c.criterio().orElseThrow().texto(null));
    }
}
