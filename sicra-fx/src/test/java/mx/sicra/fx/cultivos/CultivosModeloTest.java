package mx.sicra.fx.cultivos;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.List;
import mx.sicra.core.cultivos.DatosCultivo;
import mx.sicra.core.cultivos.FichaCultivo;
import mx.sicra.core.cultivos.GrupoCultivo;
import mx.sicra.core.cultivos.ReferenciaCE;
import mx.sicra.core.cultivos.UsoCultivo;
import org.junit.jupiter.api.Test;

/** Formulario y estado del Catálogo de cultivos, sin pantalla. */
class CultivosModeloTest {

    static final GrupoCultivo PINA = new GrupoCultivo(1, "PINA", "Piña", true, false, true, true);
    static final GrupoCultivo GRANOS = new GrupoCultivo(2, "GRANOS", "Granos", false, false, false, true);

    static FichaCultivo pina() {
        ReferenciaCE ce = new ReferenciaCE(new BigDecimal("10.00"), new BigDecimal("15.00"), new BigDecimal("30.00"),
                null, null, null, "Fúlvicos", null, null, null);
        return new FichaCultivo(1, new DatosCultivo("PIÑA", "Ananas comosus", 1, true, ce), PINA, true,
                List.of(new UsoCultivo("lotes", "lote", "lotes", 8)));
    }

    @Test
    void nuevoValidaEnVivoYExigeGrupo() {
        FormularioCultivo f = new FormularioCultivo();
        f.grupos().setAll(PINA, GRANOS);
        f.existentes().setAll(pina());
        f.cargar(null);
        assertTrue(f.grupoEditableProperty().get());
        assertEquals("", f.mensajeProperty().get());
        f.nombreProperty().set("piña");
        assertEquals("Elija el grupo del cultivo.", f.mensajeProperty().get());
        f.grupoProperty().set(GRANOS);
        assertEquals("Ya existe el cultivo PIÑA.", f.mensajeProperty().get());
        f.nombreProperty().set("sorgo");
        f.foliarMinProperty().set("3");
        assertEquals("CE foliar: capture el rango óptimo completo (mínimo y máximo).", f.mensajeProperty().get());
        f.foliarMaxProperty().set("2.5");
        assertTrue(f.mensajeProperty().get().startsWith("CE foliar: el óptimo mínimo"));
        f.foliarMaxProperty().set("4.");
        assertEquals("", f.mensajeProperty().get());
        assertTrue(f.cambiadoProperty().get());
        assertEquals("SORGO", f.datos().orElseThrow().nombre());
        assertTrue(f.propiedadesGrupoProperty().get().contains("Sin inducción floral"));
    }

    @Test
    void editarSinCambiosNoGuardaYGrupoFijo() {
        CultivosModelo m = new CultivosModelo();
        m.formulario().grupos().setAll(PINA, GRANOS);
        FichaCultivo p = pina();
        m.formulario().existentes().setAll(p);
        m.seleccionadoProperty().set(p);
        assertEquals("10", m.formulario().foliarMinProperty().get());
        assertFalse(m.formulario().grupoEditableProperty().get());
        assertFalse(m.puedeGuardarProperty().get());
        m.formulario().notasProperty().set("Banda alta: mitigar");
        assertTrue(m.puedeGuardarProperty().get());
        assertFalse(m.puedeEliminarProperty().get());
        assertEquals("Lo usan 8 lotes. No se puede eliminar: si ya no se siembra, dele de baja.", m.textoUsoProperty().get());
        assertEquals("PIÑA  ·  ID 1", m.tituloProperty().get());
    }
}
