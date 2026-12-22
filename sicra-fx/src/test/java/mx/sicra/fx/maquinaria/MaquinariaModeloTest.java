package mx.sicra.fx.maquinaria;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.util.List;
import mx.sicra.core.maquinaria.AplicaA;
import mx.sicra.core.maquinaria.DatosEquipo;
import mx.sicra.core.maquinaria.DatosServicio;
import mx.sicra.core.maquinaria.Equipo;
import mx.sicra.core.maquinaria.EstatusEquipo;
import mx.sicra.core.maquinaria.ServicioMtto;
import mx.sicra.core.maquinaria.TipoEquipo;
import mx.sicra.core.maquinaria.UnidadUso;
import org.junit.jupiter.api.Test;

/** Formularios de Maquinaria (equipo y servicio), sin pantalla. */
class MaquinariaModeloTest {

    static Equipo equipo(int id, String ne, UnidadUso u, EstatusEquipo est, int lecturas) {
        return new Equipo(id, 8, new DatosEquipo(ne, TipoEquipo.TRACTOR, "NEW HOLLAND", "TD5.90", 2019, u, est,
                LocalDate.of(2019, 3, 1), 1250000.0, 12, ""), lecturas, 0, 0, 0, 0, null, null);
    }

    @Test
    void altaValidaYTipoSugiereUnidad() {
        FormularioEquipo f = new FormularioEquipo();
        f.cargar(null);
        assertFalse(f.cambiadoProperty().get());
        f.noEconomicoProperty().set("r-01");
        f.tipoProperty().set(TipoEquipo.IMPLEMENTO);
        assertEquals(UnidadUso.NINGUNO, f.unidadProperty().get());
        f.tipoProperty().set(TipoEquipo.CAMION);
        assertEquals(UnidadUso.KM, f.unidadProperty().get());
        assertEquals("", f.mensajeProperty().get());
        assertTrue(f.cambiadoProperty().get());
        assertEquals("R-01", f.datos().orElseThrow().noEconomico());
    }

    @Test
    void noEconomicoRepetidoYAvisoDeBaja() {
        FormularioEquipo f = new FormularioEquipo();
        f.existentes().setAll(List.of(equipo(3, "T-02", UnidadUso.HORAS, EstatusEquipo.BAJA, 0)));
        f.cargar(null);
        f.noEconomicoProperty().set("t-02");
        assertTrue(f.mensajeProperty().get().contains("dado de baja"));
        f.cargar(f.existentes().get(0));
        assertEquals("", f.mensajeProperty().get());   // es él mismo
    }

    @Test
    void cargarNoMarcaCambiosYUnidadFijaNoSeMueve() {
        FormularioEquipo f = new FormularioEquipo();
        Equipo e = equipo(3, "T-02", UnidadUso.HORAS, EstatusEquipo.ACTIVO, 3);
        f.cargar(e);
        assertFalse(f.cambiadoProperty().get());
        assertTrue(f.unidadFijaProperty().get());
        f.tipoProperty().set(TipoEquipo.CAMION);
        assertEquals(UnidadUso.HORAS, f.unidadProperty().get());
        assertTrue(f.cambiadoProperty().get());
    }

    @Test
    void equipoDeBajaSeCargaSinCambiosYConservaLaBaja() {
        FormularioEquipo f = new FormularioEquipo();
        f.cargar(equipo(7, "P-05", UnidadUso.KM, EstatusEquipo.BAJA, 0));
        assertFalse(f.cambiadoProperty().get());
        assertEquals(EstatusEquipo.BAJA, f.datos().orElseThrow().estatus());
    }

    @Test
    void numerosFueraDeRangoSeExplican() {
        FormularioEquipo f = new FormularioEquipo();
        f.cargar(null);
        f.noEconomicoProperty().set("X");
        f.anioProperty().set("1800");
        assertFalse(f.mensajeProperty().get().isEmpty());
        assertFalse(f.cambiadoProperty().get());
        f.anioProperty().set("2020");
        f.vidaUtilProperty().set("80");
        assertFalse(f.mensajeProperty().get().isEmpty());
    }

    @Test
    void servicioRepetidoSinImportarMayusculas() {
        FormularioServicio f = new FormularioServicio();
        f.existentes().setAll(List.of(new ServicioMtto(1, new DatosServicio("Cambio de aceite", "", AplicaA.MOTORIZADO),
                false, 0, 0, 0)));
        f.cargar(null);
        f.nombreProperty().set("CAMBIO DE ACEITE");
        assertTrue(f.mensajeProperty().get().contains("inactivo"));
        f.nombreProperty().set("Engrasado general");
        assertEquals("", f.mensajeProperty().get());
        assertTrue(f.cambiadoProperty().get());
        f.cargar(f.existentes().get(0));
        assertFalse(f.cambiadoProperty().get());
    }
}
