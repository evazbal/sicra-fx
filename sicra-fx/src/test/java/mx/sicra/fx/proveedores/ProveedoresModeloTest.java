package mx.sicra.fx.proveedores;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.util.List;
import mx.sicra.core.proveedores.DatosProveedor;
import mx.sicra.core.proveedores.FichaProveedor;
import org.junit.jupiter.api.Test;

/** Formulario y estado del catálogo de Proveedores, sin pantalla. */
class ProveedoresModeloTest {

    static FichaProveedor ficha(int id, String razon, String rfc, boolean activo, int entradas) {
        return new FichaProveedor(id, new DatosProveedor(razon, rfc, "", "9211234567", "", "", "", "", "", null),
                activo, entradas, 0, 0, entradas > 0 ? LocalDate.of(2025, 3, 12) : null);
    }

    @Test
    void formularioValidaEnVivoYAvisaRepetidos() {
        FormularioProveedor f = new FormularioProveedor();
        f.existentes().setAll(List.of(ficha(1, "AGRO SUR", "ABC680101A1B", true, 2), ficha(2, "VIEJO", null, false, 0)));
        f.cargar(null);
        assertEquals("", f.mensajeProperty().get());          // vacío: no regaña de entrada
        assertFalse(f.cambiadoProperty().get());
        f.razonSocialProperty().set("agro  sur");
        assertEquals("Ya existe el proveedor AGRO SUR.", f.mensajeProperty().get());
        f.razonSocialProperty().set("viejo");
        assertEquals("Ya existe el proveedor VIEJO (dado de baja: puede reactivarlo).", f.mensajeProperty().get());
        f.razonSocialProperty().set("nuevo");
        f.rfcProperty().set("abc680101a1b");
        assertEquals("El RFC ABC680101A1B ya es de AGRO SUR.", f.mensajeProperty().get());
        f.rfcProperty().set("");
        f.telOficina1Property().set("(921) 123-");
        assertTrue(f.mensajeProperty().get().startsWith("El teléfono de oficina 1 debe tener 10"));
        f.telOficina1Property().set("(921) 123-4567");
        assertEquals("", f.mensajeProperty().get());
        assertTrue(f.cambiadoProperty().get());
        assertEquals("NUEVO", f.datos().orElseThrow().razonSocial());
    }

    @Test
    void editarSinCambiosNoHabilitaGuardar() {
        ProveedoresModelo m = new ProveedoresModelo();
        FichaProveedor a = ficha(1, "AGRO SUR", null, true, 2);
        m.formulario().existentes().setAll(List.of(a));
        m.seleccionadoProperty().set(a);
        assertEquals("(921) 123-4567", m.formulario().telOficina1Property().get());
        assertFalse(m.puedeGuardarProperty().get());           // su propia razón social no es «repetida»
        m.formulario().contactoProperty().set("Ana");
        assertTrue(m.puedeGuardarProperty().get());
        assertFalse(m.puedeEliminarProperty().get());          // tiene entradas
        assertEquals("Dar de baja", m.textoCambiarEstadoProperty().get());
        assertEquals("Tiene 2 entradas de almacén; el último el 12/03/2025. No se puede eliminar: si ya no le "
                + "compra, dele de baja.", m.textoUsoProperty().get());
    }

    @Test
    void bajaFiltroYEliminar() {
        ProveedoresModelo m = new ProveedoresModelo();
        FichaProveedor b = ficha(2, "VIEJO", null, false, 0);
        m.seleccionadoProperty().set(b);
        assertTrue(m.puedeEliminarProperty().get());
        assertEquals("Reactivar", m.textoCambiarEstadoProperty().get());
        assertTrue(m.textoUsoProperty().get().startsWith("De baja: no aparece al elegir proveedor"));
        assertFalse(m.pasaFiltro(b));
        m.filtroEstadoProperty().set(ProveedoresModelo.FiltroEstado.BAJAS);
        assertTrue(m.pasaFiltro(b));
        assertEquals("Nuevo proveedor", new ProveedoresModelo().tituloProperty().get());
    }
}
