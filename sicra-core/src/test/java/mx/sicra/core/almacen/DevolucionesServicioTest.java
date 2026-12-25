package mx.sicra.core.almacen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.time.LocalDate;
import java.util.List;
import mx.sicra.core.almacen.DevolucionesServicio.Captura;
import mx.sicra.core.almacen.DevolucionesServicio.EntradaDevolvible;
import mx.sicra.core.almacen.DevolucionesServicio.InsumoEntrada;
import mx.sicra.core.almacen.DevolucionesServicio.Renglon;
import mx.sicra.core.datos.PoolConexiones;
import mx.sicra.core.servicio.ErrorNegocio;
import org.junit.jupiter.api.Test;

/** Reglas de captura (sin servidor) y, con servidor, lecturas y negativas que no escriben. */
class DevolucionesServicioTest {

    static Captura captura(int entrada, LocalDate f, String ref, String obs, Renglon... r) {
        return new Captura(entrada, f, ref, obs, List.of(r));
    }

    @Test
    void reglasDeCaptura() {
        LocalDate hoy = LocalDate.now();
        Renglon r = new Renglon(1, 5);
        DevolucionesServicio.validar(captura(7, hoy, "", "", r));
        assertThrows(ErrorNegocio.class, () -> DevolucionesServicio.validar(captura(0, hoy, "", "", r)));
        assertThrows(ErrorNegocio.class, () -> DevolucionesServicio.validar(captura(7, hoy.plusDays(1), "", "", r)));
        assertThrows(ErrorNegocio.class, () -> DevolucionesServicio.validar(captura(7, hoy, "x".repeat(26), "", r)));
        assertThrows(ErrorNegocio.class, () -> DevolucionesServicio.validar(captura(7, hoy, "", "x".repeat(151), r)));
        assertThrows(ErrorNegocio.class, () -> DevolucionesServicio.validar(captura(7, hoy, "", "")));
        assertThrows(ErrorNegocio.class,
                () -> DevolucionesServicio.validar(captura(7, hoy, "", "", new Renglon(1, 0))));
        assertThrows(ErrorNegocio.class,
                () -> DevolucionesServicio.validar(captura(7, hoy, "", "", r, new Renglon(1, 1))));
    }

    @Test
    void conServidor() throws Exception {
        String host = System.getProperty("sicra.prueba.host");
        assumeTrue(host != null && !host.isBlank(), "sin -Dsicra.prueba.host");
        PoolConexiones.asegurar(host);
        int empresa, almacen, proveedor, idEntrada;
        try (var c = PoolConexiones.obtenerConexion()) {
            try (var p = c.prepareStatement("SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = "
                    + "DATABASE() AND TABLE_NAME = 'devolucionproveedor' AND COLUMN_NAME = 'idEntradaAlmacen'");
                    var rs = p.executeQuery()) {
                rs.next();
                assumeTrue(rs.getInt(1) == 1, "sin V251");
            }
            try (var p = c.prepareStatement("SELECT ea.idEmpresa, ma.idAlmacen, ea.idProveedor, ea.idEntradaAlmacen "
                    + "FROM entradaalmacen ea JOIN movalmacen ma ON ma.idMovAlmacen = ea.idMovAlmacen "
                    + "WHERE ea.Estado = 1 AND ma.idAlmacen > 0 AND EXISTS (SELECT 1 FROM detalleentradas d "
                    + "WHERE d.idEntradaAlmacen = ea.idEntradaAlmacen AND d.Estado = 1) "
                    + "AND NOT EXISTS (SELECT 1 FROM devolucionproveedor v WHERE v.idEntradaAlmacen = "
                    + "ea.idEntradaAlmacen AND v.Estado = 1) ORDER BY ea.idEntradaAlmacen DESC LIMIT 1");
                    var rs = p.executeQuery()) {
                assumeTrue(rs.next(), "sin entradas");
                empresa = rs.getInt(1);
                almacen = rs.getInt(2);
                proveedor = rs.getInt(3);
                idEntrada = rs.getInt(4);
            }
        }
        DevolucionesServicio s = new DevolucionesServicio((t, o, i) -> {
            throw new AssertionError("no debió anotar: " + t + " " + o + " " + i);
        });
        assertTrue(s.listar(0, 0, null, null, true).isEmpty());
        List<EntradaDevolvible> ents = s.entradasDevolvibles(empresa, almacen, proveedor);
        assertTrue(ents.stream().anyMatch(e -> e.id() == idEntrada), "la entrada sin devoluciones es devolvible");
        EntradaDevolvible e = s.entrada(idEntrada);
        assertEquals(proveedor, e.idProveedor());
        assertEquals(almacen, e.idAlmacen());
        List<InsumoEntrada> ins = s.insumosDeEntrada(idEntrada, 0);
        assertEquals(e.insumos(), ins.size());
        InsumoEntrada x = ins.get(0);
        assertEquals(0, x.devuelto(), 1e-9);
        assertEquals(x.recibido(), x.pendiente(), 1e-9);
        // más de lo comprado
        ErrorNegocio e1 = assertThrows(ErrorNegocio.class, () -> s.guardar(empresa,
                captura(idEntrada, LocalDate.now(), "", "", new Renglon(x.idInsumo(), x.recibido() + 1))));
        assertTrue(e1.getMessage().contains("más de lo que se compró"), e1.getMessage());
        // insumo que no viene en la entrada
        ErrorNegocio e2 = assertThrows(ErrorNegocio.class, () -> s.guardar(empresa,
                captura(idEntrada, LocalDate.now(), "", "", new Renglon(-5, 1))));
        assertTrue(e2.getMessage().contains("no viene en la entrada"), e2.getMessage());
        // anterior a la entrada
        assertThrows(ErrorNegocio.class, () -> s.guardar(empresa,
                captura(idEntrada, e.fecha().minusDays(1), "", "", new Renglon(x.idInsumo(), 0.01))));
        // de otra empresa
        assertThrows(ErrorNegocio.class, () -> s.guardar(empresa + 1000,
                captura(idEntrada, LocalDate.now(), "", "", new Renglon(x.idInsumo(), 0.01))));
    }
}
