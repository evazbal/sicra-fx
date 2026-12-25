package mx.sicra.core.almacen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.time.LocalDate;
import java.util.List;
import mx.sicra.core.almacen.EntradasServicio.Captura;
import mx.sicra.core.almacen.EntradasServicio.Entrada;
import mx.sicra.core.almacen.EntradasServicio.Renglon;
import mx.sicra.core.datos.PoolConexiones;
import mx.sicra.core.lotes.RegistroCambios;
import mx.sicra.core.servicio.ErrorNegocio;
import org.junit.jupiter.api.Test;

/** Reglas de captura (sin servidor) y, con servidor, lecturas y negativas que no escriben. */
class EntradasServicioTest {

    static Captura captura(int prov, LocalDate f, String doc, String obs, Renglon... r) {
        return new Captura(prov, f, doc, obs, List.of(r));
    }

    @Test
    void reglasDeCaptura() {
        LocalDate hoy = LocalDate.now();
        Renglon r = new Renglon(1, 5);
        EntradasServicio.validar(captura(1, hoy, "F-1", "", r));
        assertThrows(ErrorNegocio.class, () -> EntradasServicio.validar(captura(0, hoy, "F-1", "", r)));
        assertThrows(ErrorNegocio.class, () -> EntradasServicio.validar(captura(1, hoy.plusDays(1), "F-1", "", r)));
        assertThrows(ErrorNegocio.class, () -> EntradasServicio.validar(captura(1, hoy, " ", "", r)));
        assertThrows(ErrorNegocio.class, () -> EntradasServicio.validar(captura(1, hoy, "x".repeat(21), "", r)));
        assertThrows(ErrorNegocio.class, () -> EntradasServicio.validar(captura(1, hoy, "F", "x".repeat(151), r)));
        assertThrows(ErrorNegocio.class, () -> EntradasServicio.validar(captura(1, hoy, "F", "")));
        assertThrows(ErrorNegocio.class, () -> EntradasServicio.validar(captura(1, hoy, "F", "", new Renglon(1, 0))));
        assertThrows(ErrorNegocio.class, () -> EntradasServicio.validar(captura(1, hoy, "F", "", r, new Renglon(1, 2))));
    }

    @Test
    void conServidor() throws Exception {
        String host = System.getProperty("sicra.prueba.host");
        assumeTrue(host != null && !host.isBlank(), "sin -Dsicra.prueba.host");
        PoolConexiones.asegurar(host);
        EntradasServicio s = new EntradasServicio((t, o, i) -> {
            throw new AssertionError("no debió anotar: " + t + " " + o + " " + i);
        });
        int empresa, almacen;
        try (Connection c = PoolConexiones.obtenerConexion(); PreparedStatement p = c.prepareStatement(
                "SELECT ea.idEmpresa, ma.idAlmacen FROM entradaalmacen ea JOIN movalmacen ma USING (idMovAlmacen) "
                + "WHERE ea.Estado = 1 AND ma.idAlmacen IS NOT NULL AND ea.idEmpresa IS NOT NULL LIMIT 1");
                ResultSet rs = p.executeQuery()) {
            assumeTrue(rs.next(), "sin entradas");
            empresa = rs.getInt(1);
            almacen = rs.getInt(2);
        }
        List<Entrada> activas = s.listar(empresa, almacen, null, null, false);
        assertFalse(activas.isEmpty());
        assertTrue(activas.stream().allMatch(Entrada::activa));
        List<Entrada> todas = s.listar(empresa, almacen, null, null, true);
        assertTrue(todas.size() >= activas.size());
        for (Entrada e : todas) {
            assertEquals(e.insumos(), s.detalle(e.id()).size(), "insumos de la entrada " + e.id());
        }
        Entrada e = activas.get(0);
        // «S/N» nunca es repetido; un documento real repetido devuelve el folio de la otra
        assertTrue(s.documentoRepetido(empresa, e.idProveedor(), "s/n", 0).isEmpty());
        if (!e.documento().isBlank() && !e.documento().equalsIgnoreCase("S/N")) {
            assertTrue(s.documentoRepetido(empresa, e.idProveedor(), e.documento(), 0).isPresent());
            assertTrue(s.documentoRepetido(empresa, e.idProveedor(), e.documento(), e.id()).isEmpty()
                    || s.documentoRepetido(empresa, e.idProveedor(), e.documento(), e.id()).get() != e.id());
        }
        // una entrada ya consumida no se cancela ni se reduce (se niega antes de escribir)
        Integer consumida = null;
        int insumo = 0;
        double cant = 0;
        try (Connection c = PoolConexiones.obtenerConexion(); PreparedStatement p = c.prepareStatement(
                "SELECT d.idEntradaAlmacen, d.idInsumos, d.Cantidad FROM detalleentradas d "
                + "JOIN entradaalmacen ea USING (idEntradaAlmacen) JOIN movalmacen ma USING (idMovAlmacen) "
                + "LEFT JOIN inventario_almacen ia ON ia.idAlmacen = ma.idAlmacen AND ia.idInsumos = d.idInsumos "
                + "WHERE d.Estado = 1 AND ea.Estado = 1 AND ma.idAlmacen IS NOT NULL "
                + "AND IFNULL(ia.Existencia,0) + 0.001 < d.Cantidad LIMIT 1"); ResultSet rs = p.executeQuery()) {
            if (rs.next()) {
                consumida = rs.getInt(1);
                insumo = rs.getInt(2);
                cant = rs.getDouble(3);
            }
        }
        if (consumida != null) {
            int id = consumida;
            ErrorNegocio en = assertThrows(ErrorNegocio.class, () -> s.cancelar(id));
            assertTrue(en.getMessage().contains("existencia suficiente"), en.getMessage());
            Entrada x = s.listar(empresa, 0, null, null, false).stream().filter(y -> y.id() == id).findFirst()
                    .orElseThrow();
            List<Renglon> otros = new java.util.ArrayList<>();
            for (EntradasServicio.Linea l : s.detalle(id)) {
                if (l.idInsumo() != insumo) {
                    otros.add(new Renglon(l.idInsumo(), l.cantidad()));
                }
            }
            otros.add(new Renglon(insumo, cant / 1000));
            Captura menos = new Captura(x.idProveedor(), x.fecha(), x.documento().isBlank() ? "S/N" : x.documento(),
                    x.observaciones(), otros);
            ErrorNegocio en2 = assertThrows(ErrorNegocio.class, () -> s.modificar(id, menos));
            assertTrue(en2.getMessage().contains("ya salió del almacén"), en2.getMessage());
        }
        // sin cambios: no escribe ni anota
        List<Renglon> mismos = new java.util.ArrayList<>();
        s.detalle(e.id()).forEach(l -> mismos.add(new Renglon(l.idInsumo(), l.cantidad())));
        if (!e.documento().isBlank()) {
            assertFalse(s.modificar(e.id(), new Captura(e.idProveedor(), e.fecha(), e.documento(), e.observaciones(),
                    mismos)).hubo());
        }
    }
}
