package mx.sicra.core.almacen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.time.LocalDate;
import java.util.List;
import mx.sicra.core.almacen.SobrantesServicio.Captura;
import mx.sicra.core.almacen.SobrantesServicio.InsumoSalida;
import mx.sicra.core.almacen.SobrantesServicio.Renglon;
import mx.sicra.core.almacen.SobrantesServicio.SalidaSobrable;
import mx.sicra.core.datos.PoolConexiones;
import mx.sicra.core.servicio.ErrorNegocio;
import org.junit.jupiter.api.Test;

/** Reglas de captura (sin servidor) y, con servidor, lecturas y negativas que no escriben. */
class SobrantesServicioTest {

    static Captura captura(int salida, LocalDate f, String obs, Renglon... r) {
        return new Captura(salida, f, obs, List.of(r));
    }

    @Test
    void reglasDeCaptura() {
        LocalDate hoy = LocalDate.now();
        Renglon r = new Renglon(1, 5);
        SobrantesServicio.validar(captura(7, hoy, "", r));
        assertThrows(ErrorNegocio.class, () -> SobrantesServicio.validar(captura(0, hoy, "", r)));
        assertThrows(ErrorNegocio.class, () -> SobrantesServicio.validar(captura(7, hoy.plusDays(1), "", r)));
        assertThrows(ErrorNegocio.class, () -> SobrantesServicio.validar(captura(7, hoy, "x".repeat(151), r)));
        assertThrows(ErrorNegocio.class, () -> SobrantesServicio.validar(captura(7, hoy, "")));
        assertThrows(ErrorNegocio.class, () -> SobrantesServicio.validar(captura(7, hoy, "", new Renglon(1, 0))));
        assertThrows(ErrorNegocio.class,
                () -> SobrantesServicio.validar(captura(7, hoy, "", r, new Renglon(1, 1))));
    }

    @Test
    void conServidor() throws Exception {
        String host = System.getProperty("sicra.prueba.host");
        assumeTrue(host != null && !host.isBlank(), "sin -Dsicra.prueba.host");
        PoolConexiones.asegurar(host);
        int empresa, almacen, idSalida, idLote;
        try (var c = PoolConexiones.obtenerConexion(); var p = c.prepareStatement("SELECT pr.idEmpresa, ma.idAlmacen, "
                + "sa.idSalidaAlmacen, sa.idLote FROM salidaalmacen sa JOIN movalmacen ma ON ma.idMovAlmacen = "
                + "sa.idMovAlmacen JOIN predios pr ON pr.idPredio = sa.idPredio WHERE sa.Estado = 1 AND ma.idAlmacen > 0 "
                + "AND EXISTS (SELECT 1 FROM detallesalidas d WHERE d.idSalidaAlmacen = sa.idSalidaAlmacen AND "
                + "d.Estado = 1) AND NOT EXISTS (SELECT 1 FROM sobrantecampo s WHERE s.idSalidaAlmacen = "
                + "sa.idSalidaAlmacen AND s.Estado = 1) ORDER BY sa.idSalidaAlmacen DESC LIMIT 1");
                var rs = p.executeQuery()) {
            assumeTrue(rs.next(), "sin salidas");
            empresa = rs.getInt(1);
            almacen = rs.getInt(2);
            idSalida = rs.getInt(3);
            idLote = rs.getInt(4);
        }
        SobrantesServicio s = new SobrantesServicio((t, o, i) -> {
            throw new AssertionError("no debió anotar: " + t + " " + o + " " + i);
        });
        assertTrue(s.listar(0, 0, null, null, true).isEmpty());
        List<SalidaSobrable> sal = s.salidasSobrables(empresa, almacen, idLote);
        assertTrue(sal.stream().anyMatch(x -> x.id() == idSalida), "la salida sin sobrantes es sobrable");
        assertTrue(sal.stream().allMatch(x -> x.idLote() == idLote));
        SalidaSobrable x = s.salida(idSalida);
        assertEquals(almacen, x.idAlmacen());
        List<InsumoSalida> ins = s.insumosDeSalida(idSalida, 0);
        assertEquals(x.insumos(), ins.size());
        InsumoSalida i0 = ins.get(0);
        assertEquals(0, i0.regresado(), 1e-9);
        ErrorNegocio e1 = assertThrows(ErrorNegocio.class, () -> s.guardar(empresa,
                captura(idSalida, LocalDate.now(), "", new Renglon(i0.idInsumo(), i0.salio() + 1))));
        assertTrue(e1.getMessage().contains("más de lo que salió"), e1.getMessage());
        ErrorNegocio e2 = assertThrows(ErrorNegocio.class, () -> s.guardar(empresa,
                captura(idSalida, LocalDate.now(), "", new Renglon(-5, 1))));
        assertTrue(e2.getMessage().contains("no salió en la salida"), e2.getMessage());
        assertThrows(ErrorNegocio.class, () -> s.guardar(empresa,
                captura(idSalida, x.fecha().minusDays(1), "", new Renglon(i0.idInsumo(), 0.01))));
        assertThrows(ErrorNegocio.class, () -> s.guardar(empresa + 1000,
                captura(idSalida, LocalDate.now(), "", new Renglon(i0.idInsumo(), 0.01))));
    }
}
