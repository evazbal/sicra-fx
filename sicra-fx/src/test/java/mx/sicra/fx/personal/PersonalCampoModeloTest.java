package mx.sicra.fx.personal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.util.List;
import mx.sicra.core.municipios.Municipio;
import mx.sicra.core.municipios.UsosMunicipio;
import mx.sicra.core.personal.FichaEmpleado;
import mx.sicra.core.personal.ResumenGrupo;
import org.junit.jupiter.api.Test;

/** Formulario y modelo del catálogo Personal de Campo, sin pantalla. */
class PersonalCampoModeloTest {

    final Municipio soteapan = new Municipio(5, "SOTEAPAN", 30, "Veracruz", "Ver.", new UsosMunicipio(0, 3, 0, 0));
    final ResumenGrupo sot = new ResumenGrupo(1, "SOTEAPAN", 105, 0);
    final ResumenGrupo hue = new ResumenGrupo(2, "HUEYAPAN", 70, 2);
    final FichaEmpleado ana = new FichaEmpleado(10, "ANA LOPEZ", 5, "SOTEAPAN, Ver.", "", "9211234567", null, null, null,
            1, "SOTEAPAN", true, 12, LocalDate.of(2025, 3, 12));
    final FichaEmpleado beto = new FichaEmpleado(11, "BETO", 5, "SOTEAPAN, Ver.", "LA ESPERANZA", "921", null, null, null,
            2, "HUEYAPAN", false, 0, null);

    PersonalCampoModelo modelo() {
        PersonalCampoModelo m = new PersonalCampoModelo();
        m.formulario().municipios().setAll(List.of(soteapan));
        m.formulario().grupos().setAll(List.of(sot, hue));
        return m;
    }

    @Test
    void cargaYDetectaCambios() {
        PersonalCampoModelo m = modelo();
        FormularioEmpleado f = m.formulario();
        m.seleccionadoProperty().set(ana);
        assertEquals("(921) 123-4567", f.telParticularProperty().get());
        assertEquals(soteapan, f.municipioProperty().get());
        assertEquals(sot, f.grupoProperty().get());
        assertFalse(f.cambiadoProperty().get());
        assertFalse(m.puedeGuardarProperty().get());
        f.localidadProperty().set("Ocotal");
        assertTrue(m.puedeGuardarProperty().get());
        f.telContactoProperty().set("(229) 12");
        assertEquals("El teléfono de contacto debe tener 10 dígitos (lleva 5).", f.mensajeProperty().get());
        assertFalse(m.puedeGuardarProperty().get());
    }

    @Test
    void datoViejoInvalidoNoBloqueaSiNoSeToca() {
        PersonalCampoModelo m = modelo();
        m.seleccionadoProperty().set(beto);   // teléfono viejo de 3 dígitos
        assertEquals("921", m.formulario().telParticularProperty().get());   // la máscara del campo lo muestra «(921»
        assertEquals("El teléfono particular debe tener 10 dígitos (lleva 3).", m.formulario().mensajeProperty().get());
        assertFalse(m.puedeGuardarProperty().get());
        m.formulario().telParticularProperty().set("");
        assertTrue(m.puedeGuardarProperty().get());
    }

    @Test
    void nuevaConElGrupoDelFiltroYSinRegañarDeEntrada() {
        PersonalCampoModelo m = modelo();
        m.filtroGrupoProperty().set(hue);
        m.seleccionadoProperty().set(ana);
        m.seleccionadoProperty().set(null);
        assertEquals(hue, m.formulario().grupoProperty().get());
        assertEquals("", m.formulario().mensajeProperty().get());
        assertEquals("Nueva persona", m.tituloProperty().get());
        m.formulario().nombreProperty().set("carlos");
        assertEquals("Elija el municipio.", m.formulario().mensajeProperty().get());
        m.formulario().municipioProperty().set(soteapan);
        assertTrue(m.puedeGuardarProperty().get());
        assertEquals("CARLOS", m.formulario().datos().orElseThrow().nombre());
    }

    @Test
    void filtrosEstadoYAcciones() {
        PersonalCampoModelo m = modelo();
        assertTrue(m.pasaFiltro(ana));
        assertFalse(m.pasaFiltro(beto));
        m.filtroEstadoProperty().set(PersonalCampoModelo.FiltroEstado.BAJAS);
        assertTrue(m.pasaFiltro(beto));
        m.filtroEstadoProperty().set(PersonalCampoModelo.FiltroEstado.TODOS);
        m.filtroGrupoProperty().set(sot);
        assertTrue(m.pasaFiltro(ana));
        assertFalse(m.pasaFiltro(beto));

        m.seleccionadoProperty().set(ana);
        assertEquals("Dar de baja", m.textoCambiarEstadoProperty().get());
        assertFalse(m.puedeEliminarProperty().get());   // participó
        assertEquals("Participó 12 veces; la última el 12/03/2025. No se puede eliminar: si ya no trabaja, dele de baja.",
                m.textoHistorialProperty().get());
        m.seleccionadoProperty().set(beto);
        assertEquals("Reactivar", m.textoCambiarEstadoProperty().get());
        assertTrue(m.puedeEliminarProperty().get());
        assertEquals("BETO  ·  ID 11  (de baja)", m.tituloProperty().get());
        assertTrue(m.textoHistorialProperty().get().startsWith("De baja: no aparece al seleccionar personal"));
        m.ocupadoProperty().set(true);
        assertFalse(m.puedeEliminarProperty().get());
        assertEquals("", PersonalCampoModelo.historial(null));
    }
}
