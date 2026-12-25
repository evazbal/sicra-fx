package mx.sicra.core.almacen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import mx.sicra.core.almacen.TraspasosServicio.Captura;
import mx.sicra.core.almacen.TraspasosServicio.Renglon;
import mx.sicra.core.almacen.TraspasosServicio.Traspaso;
import mx.sicra.core.datos.PoolConexiones;
import mx.sicra.core.servicio.ErrorNegocio;
import org.junit.jupiter.api.Test;

/** Reglas de captura (sin servidor) y, con servidor, lecturas y negativas que no escriben. */
class TraspasosServicioTest {

    static Captura captura(int destino, LocalDate f, String ref, String obs, Renglon... r) {
        return new Captura(destino, f, ref, obs, List.of(r));
    }

    @Test
    void reglasDeCaptura() {
        LocalDate hoy = LocalDate.now();
        Renglon r = new Renglon(1, 5);
        TraspasosServicio.validar(captura(2, hoy, "", "", r));
        assertThrows(ErrorNegocio.class, () -> TraspasosServicio.validar(captura(0, hoy, "", "", r)));
        assertThrows(ErrorNegocio.class, () -> TraspasosServicio.validar(captura(2, hoy.plusDays(1), "", "", r)));
        assertThrows(ErrorNegocio.class, () -> TraspasosServicio.validar(captura(2, hoy, "x".repeat(26), "", r)));
        assertThrows(ErrorNegocio.class, () -> TraspasosServicio.validar(captura(2, hoy, "", "x".repeat(151), r)));
        assertThrows(ErrorNegocio.class, () -> TraspasosServicio.validar(captura(2, hoy, "", "")));
        assertThrows(ErrorNegocio.class, () -> TraspasosServicio.validar(captura(2, hoy, "", "", new Renglon(1, 0))));
        assertThrows(ErrorNegocio.class,
                () -> TraspasosServicio.validar(captura(2, hoy, "", "", r, new Renglon(1, 1))));
    }

    @Test
    void conServidor() throws Exception {
        String host = System.getProperty("sicra.prueba.host");
        assumeTrue(host != null && !host.isBlank(), "sin -Dsicra.prueba.host");
        PoolConexiones.asegurar(host);
        TraspasosServicio s = new TraspasosServicio((t, o, i) -> {
            throw new AssertionError("no debió anotar: " + t + " " + o + " " + i);
        });
        List<Traspaso> todos = s.listar(0, 0, null, null, true);
        // sin empresa no hay nada; buscar uno de verdad
        Traspaso x = null;
        for (int emp = 1; emp <= 20 && x == null; emp++) {
            List<Traspaso> l = s.listar(emp, 0, null, null, false);
            if (!l.isEmpty()) {
                x = l.get(0);
            }
        }
        assertTrue(todos.isEmpty());
        assumeTrue(x != null, "sin traspasos activos");
        int empresa;
        try (var c = PoolConexiones.obtenerConexion(); var p = c.prepareStatement(
                "SELECT idEmpresa FROM traspaso_almacen WHERE idTraspaso = " + x.id()); var rs = p.executeQuery()) {
            rs.next();
            empresa = rs.getInt(1);
        }
        Traspaso t = x;
        // visible desde el origen y desde el destino, con su sentido
        assertTrue(s.listar(empresa, t.idOrigen(), null, null, false).stream().anyMatch(y -> y.id() == t.id()));
        assertTrue(s.listar(empresa, t.idDestino(), null, null, false).stream().anyMatch(y -> y.id() == t.id()));
        assertTrue(t.saleDe(t.idOrigen()) && !t.saleDe(t.idDestino()));
        for (Traspaso y : s.listar(empresa, 0, null, null, true)) {
            assertEquals(y.insumos(), s.detalle(y.id()).size(), "insumos del traspaso " + y.id());
        }
        List<Renglon> mismos = new ArrayList<>();
        s.detalle(t.id()).forEach(l -> mismos.add(new Renglon(l.idInsumo(), l.cantidad())));
        // sin cambios: no escribe
        assertFalse(s.modificar(t.id(), new Captura(t.idDestino(), t.fecha(), t.referencia(), t.observaciones(),
                mismos)).hubo());
        // el destino no cambia
        assertThrows(ErrorNegocio.class, () -> s.modificar(t.id(), new Captura(t.idOrigen(), t.fecha(), "", "", mismos)));
        // no alcanza el origen: alta y aumento se niegan antes de escribir
        Renglon mucho = new Renglon(mismos.get(0).idInsumo(), 1e12);
        ErrorNegocio e1 = assertThrows(ErrorNegocio.class,
                () -> s.guardar(empresa, t.idOrigen(), new Captura(t.idDestino(), LocalDate.now(), "", "", List.of(mucho))));
        assertTrue(e1.getMessage().contains("No alcanza"), e1.getMessage());
        assertThrows(ErrorNegocio.class,
                () -> s.modificar(t.id(), new Captura(t.idDestino(), t.fecha(), "", "", List.of(mucho))));
        // mismo origen y destino
        assertThrows(ErrorNegocio.class,
                () -> s.guardar(empresa, t.idOrigen(), new Captura(t.idOrigen(), LocalDate.now(), "", "", mismos)));
        // el regreso propone del destino al origen, sin pasar de lo traspasado
        try {
            var r = s.regreso(t.id());
            assertEquals(t.idDestino(), r.idOrigen());
            assertEquals(t.idOrigen(), r.idDestino());
            for (Renglon rr : r.renglones()) {
                double tras = mismos.stream().filter(m -> m.idInsumo() == rr.idInsumo()).findFirst().orElseThrow()
                        .cantidad();
                assertTrue(rr.cantidad() <= tras + 1e-9);
            }
        } catch (ErrorNegocio sinNada) {
            assertTrue(sinNada.getMessage().contains("ya no queda"));
        }
    }
}
