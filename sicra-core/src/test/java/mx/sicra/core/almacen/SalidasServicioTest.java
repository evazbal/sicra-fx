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
import java.util.ArrayList;
import java.util.List;
import mx.sicra.core.almacen.SalidasServicio.Captura;
import mx.sicra.core.almacen.SalidasServicio.Renglon;
import mx.sicra.core.almacen.SalidasServicio.Salida;
import mx.sicra.core.datos.PoolConexiones;
import mx.sicra.core.servicio.ErrorNegocio;
import org.junit.jupiter.api.Test;

/** Reglas de captura (sin servidor) y, con servidor, lecturas y negativas que no escriben. */
class SalidasServicioTest {

    static Captura captura(int predio, int ciclo, int lote, LocalDate f, String ot, String obs, Renglon... r) {
        return new Captura(predio, ciclo, lote, f, ot, obs, List.of(r));
    }

    @Test
    void reglasDeCaptura() {
        LocalDate hoy = LocalDate.now();
        Renglon r = new Renglon(1, 5);
        SalidasServicio.validar(captura(1, 1, 1, hoy, "OT-1", "", r));
        assertThrows(ErrorNegocio.class, () -> SalidasServicio.validar(captura(0, 1, 1, hoy, "OT", "", r)));
        assertThrows(ErrorNegocio.class, () -> SalidasServicio.validar(captura(1, 0, 1, hoy, "OT", "", r)));
        assertThrows(ErrorNegocio.class, () -> SalidasServicio.validar(captura(1, 1, 0, hoy, "OT", "", r)));
        assertThrows(ErrorNegocio.class, () -> SalidasServicio.validar(captura(1, 1, 1, hoy.plusDays(1), "OT", "", r)));
        assertThrows(ErrorNegocio.class, () -> SalidasServicio.validar(captura(1, 1, 1, hoy, " ", "", r)));
        assertThrows(ErrorNegocio.class, () -> SalidasServicio.validar(captura(1, 1, 1, hoy, "x".repeat(26), "", r)));
        assertThrows(ErrorNegocio.class, () -> SalidasServicio.validar(captura(1, 1, 1, hoy, "OT", "x".repeat(151), r)));
        assertThrows(ErrorNegocio.class, () -> SalidasServicio.validar(captura(1, 1, 1, hoy, "OT", "")));
        assertThrows(ErrorNegocio.class, () -> SalidasServicio.validar(captura(1, 1, 1, hoy, "OT", "", new Renglon(1, 0))));
        assertThrows(ErrorNegocio.class,
                () -> SalidasServicio.validar(captura(1, 1, 1, hoy, "OT", "", r, new Renglon(1, 2))));
    }

    @Test
    void conServidor() throws Exception {
        String host = System.getProperty("sicra.prueba.host");
        assumeTrue(host != null && !host.isBlank(), "sin -Dsicra.prueba.host");
        PoolConexiones.asegurar(host);
        SalidasServicio s = new SalidasServicio((t, o, i) -> {
            throw new AssertionError("no debió anotar: " + t + " " + o + " " + i);
        });
        int empresa, almacen;
        try (Connection c = PoolConexiones.obtenerConexion(); PreparedStatement p = c.prepareStatement(
                "SELECT pr.idEmpresa, ma.idAlmacen FROM salidaalmacen sa JOIN movalmacen ma USING (idMovAlmacen) "
                + "JOIN predios pr ON pr.idPredio = sa.idPredio WHERE sa.Estado = 1 AND ma.idAlmacen IS NOT NULL "
                + "LIMIT 1"); ResultSet rs = p.executeQuery()) {
            assumeTrue(rs.next(), "sin salidas");
            empresa = rs.getInt(1);
            almacen = rs.getInt(2);
        }
        List<Salida> activas = s.listar(empresa, almacen, null, null, false);
        assertFalse(activas.isEmpty());
        assertTrue(activas.stream().allMatch(Salida::activa));
        List<Salida> todas = s.listar(empresa, almacen, null, null, true);
        assertTrue(todas.size() >= activas.size());
        for (Salida x : todas) {
            assertEquals(x.insumos(), s.detalle(x.id()).size(), "insumos de la salida " + x.id());
        }
        Salida x = activas.get(0);
        List<Renglon> mismos = new ArrayList<>();
        s.detalle(x.id()).forEach(l -> mismos.add(new Renglon(l.idInsumo(), l.cantidad())));
        // sin cambios: no escribe ni anota
        assertFalse(s.modificar(empresa, x.id(), new Captura(x.idPredio(), x.idCiclo(), x.idLote(), x.fecha(),
                x.ordenTecnica().isBlank() ? "N/A" : x.ordenTecnica(), x.observaciones(), mismos)).hubo()
                || x.ordenTecnica().isBlank());
        // no alcanza la existencia: alta y aumento se niegan antes de escribir
        Renglon mucho = new Renglon(mismos.get(0).idInsumo(), 1e12);
        Captura excesiva = new Captura(x.idPredio(), x.idCiclo(), x.idLote(), x.fecha(), "OT-PRUEBA", "", List.of(mucho));
        ErrorNegocio e1 = assertThrows(ErrorNegocio.class, () -> s.guardar(empresa, almacen, excesiva));
        assertTrue(e1.getMessage().contains("No alcanza la existencia"), e1.getMessage());
        ErrorNegocio e2 = assertThrows(ErrorNegocio.class, () -> s.modificar(empresa, x.id(), excesiva));
        assertTrue(e2.getMessage().contains("no alcanza la existencia"), e2.getMessage());
        // destino incongruente: lote de otro predio
        Captura mal = new Captura(x.idPredio() + 100000, x.idCiclo(), x.idLote(), x.fecha(), "OT", "", mismos);
        ErrorNegocio e3 = assertThrows(ErrorNegocio.class, () -> s.guardar(empresa, almacen, mal));
        assertTrue(e3.getMessage().contains("no pertenece"), e3.getMessage());
        // catálogos del destino: el de la salida aparece
        assertTrue(s.predios(empresa).stream().anyMatch(o -> o.id() == x.idPredio()));
        assertTrue(s.ciclos(x.idPredio()).stream().anyMatch(o -> o.id() == x.idCiclo()));
        assertTrue(s.lotes(x.idPredio(), x.idCiclo()).stream().anyMatch(o -> o.id() == x.idLote() && o.melgas() > 0));
        s.ordenesDelLote(x.idLote());
        assertEquals(1, s.existencias(almacen, List.of(mismos.get(0).idInsumo())).size());
        // una cancelada no se modifica ni se vuelve a cancelar
        for (Salida y : todas) {
            if (!y.activa()) {
                assertThrows(ErrorNegocio.class, () -> s.cancelar(y.id()));
                break;
            }
        }
    }
}
