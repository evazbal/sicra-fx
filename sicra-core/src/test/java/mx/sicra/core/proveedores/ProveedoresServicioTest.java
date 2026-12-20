package mx.sicra.core.proveedores;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import mx.sicra.core.servicio.ErrorNegocio;
import org.junit.jupiter.api.Test;

/** Reglas de {@link ProveedoresServicio} con un repositorio en memoria. */
class ProveedoresServicioTest {

    static DatosProveedor datos(String razon) {
        return new DatosProveedor(razon, null, "", "", "", "", "", "", "", null);
    }

    /** Repositorio en memoria. */
    static class EnMemoria implements ProveedoresRepositorio {
        final List<FichaProveedor> l = new ArrayList<>();
        int sig = 1, actualizaciones;

        @Override public List<FichaProveedor> listar() { return List.copyOf(l); }
        @Override public Optional<FichaProveedor> buscar(int id) { return l.stream().filter(f -> f.id() == id).findFirst(); }
        @Override public Optional<FichaProveedor> buscarPorRazonSocial(String r) {
            return l.stream().filter(f -> f.razonSocial().equalsIgnoreCase(r.trim())).findFirst();
        }
        @Override public Optional<FichaProveedor> buscarPorRfc(String rfc) {
            return l.stream().filter(f -> rfc.equalsIgnoreCase(f.datos().rfc())).findFirst();
        }
        @Override public int insertar(DatosProveedor d) { l.add(new FichaProveedor(sig, d, true, 0, 0, 0, null)); return sig++; }
        @Override public void actualizar(int id, DatosProveedor d) {
            actualizaciones++;
            FichaProveedor f = buscar(id).orElseThrow();
            l.set(l.indexOf(f), new FichaProveedor(id, d, f.activo(), f.entradas(), f.devoluciones(), f.combustibles(), null));
        }
        @Override public void cambiarActivo(int id, boolean a) {
            FichaProveedor f = buscar(id).orElseThrow();
            l.set(l.indexOf(f), new FichaProveedor(id, f.datos(), a, f.entradas(), f.devoluciones(), f.combustibles(), null));
        }
        @Override public void borrar(int id) { l.removeIf(f -> f.id() == id); }
    }

    @Test
    void normalizaYValida() {
        DatosProveedor d = ProveedoresServicio.validar(new DatosProveedor("  agro   del sur  ", " abc 680101 a1b ",
                " calle 5 ", "(921) 123-4567", "", " Ventas@Agro.MX ", "  juan  ", "921 765 4321", "", "  "));
        assertEquals("AGRO DEL SUR", d.razonSocial());
        assertEquals("ABC680101A1B", d.rfc());
        assertEquals("calle 5", d.direccion());
        assertEquals("9211234567", d.telOficina1());
        assertEquals("", d.telOficina2());
        assertEquals("ventas@agro.mx", d.correoEmpresa());
        assertEquals("juan", d.contacto());
        assertEquals("9217654321", d.telContacto());
        assertNull(d.notas());
        assertEquals("XAXX010101000", ProveedoresServicio.validar(
                new DatosProveedor("X", "xaxx010101000", "", "", "", "", "", "", "", null)).rfc());
    }

    @Test
    void mensajesDeValidacion() {
        assertEquals("Escriba la razón social del proveedor.", error(datos("   ")));
        assertTrue(error(new DatosProveedor("X", "ABC12", "", "", "", "", "", "", "", null)).startsWith("El RFC lleva 12"));
        assertEquals("El teléfono de oficina 1 debe tener 10 dígitos (lleva 7).",
                error(new DatosProveedor("X", null, "", "1234567", "", "", "", "", "", null)));
        assertTrue(error(new DatosProveedor("X", null, "", "", "", "ventas@", "", "", "", null))
                .startsWith("El correo de la empresa no tiene"));
        assertTrue(error(datos("X".repeat(81))).startsWith("La razón social admite hasta 80"));
    }

    static String error(DatosProveedor d) {
        return assertThrows(ErrorNegocio.class, () -> ProveedoresServicio.validar(d)).getMessage();
    }

    @Test
    void unicosSinCambiosBajaYBorrado() throws SQLException {
        EnMemoria repo = new EnMemoria();
        ProveedoresServicio s = new ProveedoresServicio(repo);
        FichaProveedor a = s.crear(new DatosProveedor("agro sur", "ABC680101A1B", "", "", "", "", "", "", "", null));
        assertEquals("AGRO SUR", a.razonSocial());
        assertEquals("Ya existe el proveedor AGRO SUR.",
                assertThrows(ErrorNegocio.class, () -> s.crear(datos(" Agro  Sur "))).getMessage());
        assertEquals("El RFC ABC680101A1B ya es de AGRO SUR.", assertThrows(ErrorNegocio.class,
                () -> s.crear(new DatosProveedor("OTRO", "abc680101a1b", "", "", "", "", "", "", "", null))).getMessage());
        assertSame(a, s.actualizar(a.id(), a.datos()));          // sin cambios: no escribe
        assertEquals(0, repo.actualizaciones);
        s.darDeBaja(a.id());
        assertFalse(s.activos().stream().anyMatch(f -> f.id() == a.id()));
        assertEquals("Ya existe el proveedor AGRO SUR (dado de baja: puede reactivarlo).",
                assertThrows(ErrorNegocio.class, () -> s.crear(datos("AGRO SUR"))).getMessage());
        assertTrue(s.reactivar(a.id()).activo());
        repo.l.set(0, new FichaProveedor(a.id(), a.datos(), true, 3, 1, 0, null));
        assertEquals("No se puede eliminar a AGRO SUR: tiene 3 entradas de almacén y 1 devolución. Dele de baja: "
                + "deja de aparecer en los selectores y conserva sus movimientos.",
                assertThrows(ErrorNegocio.class, () -> s.eliminar(a.id())).getMessage());
        FichaProveedor b = s.crear(datos("SIN USO"));
        s.eliminar(b.id());
        assertTrue(repo.buscar(b.id()).isEmpty());
    }

    @Test
    void textoDeUsos() {
        assertEquals("sin movimientos", ProveedoresServicio.usos(new FichaProveedor(1, datos("X"), true, 0, 0, 0, null)));
        assertEquals("1 entrada de almacén, 2 devoluciones y 1 compra de combustible",
                ProveedoresServicio.usos(new FichaProveedor(1, datos("X"), true, 1, 2, 1, null)));
        assertEquals("(921) 123-4567", ProveedoresServicio.formatoTelefono("9211234567"));
    }
}
