package mx.sicra.core.almacen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.time.LocalDate;
import java.util.List;
import mx.sicra.core.almacen.ExistenciasServicio.Clase;
import mx.sicra.core.almacen.ExistenciasServicio.Existencia;
import mx.sicra.core.almacen.ExistenciasServicio.Kardex;
import mx.sicra.core.almacen.ExistenciasServicio.Movimiento;
import mx.sicra.core.datos.PoolConexiones;
import org.junit.jupiter.api.Test;

/** Saldo del kardex (sin servidor) y, con servidor, que cada existencia cuadre con sus movimientos. */
class ExistenciasServicioTest {

    static Movimiento m(String fecha, Clase c, double entra, double sale, boolean activo) {
        return new Movimiento(LocalDate.parse(fecha), null, c, "", 1, "", "", entra, sale, 0, activo);
    }

    @Test
    void saldoPorPeriodo() {
        List<Movimiento> t = List.of(m("2026-01-05", Clase.COMPRA, 100, 0, true),
                m("2026-02-01", Clase.CAMPO, 0, 30, true), m("2026-02-10", Clase.CAMPO, 0, 50, false),
                m("2026-03-01", Clase.SOBRANTE, 5, 0, true), m("2026-04-01", Clase.AJUSTE, 0, 10, true));
        Kardex k = ExistenciasServicio.armar(t, 65, 0, null, null, false);
        assertEquals(0, k.saldoInicial(), 1e-9);
        assertEquals(4, k.movimientos().size());
        assertEquals(105, k.entro(), 1e-9);
        assertEquals(40, k.salio(), 1e-9);
        assertEquals(65, k.saldoFinal(), 1e-9);
        assertFalse(k.descuadre());
        Kardex p = ExistenciasServicio.armar(t, 65, 0, LocalDate.parse("2026-02-05"), LocalDate.parse("2026-03-31"),
                true);
        assertEquals(70, p.saldoInicial(), 1e-9);
        assertEquals(2, p.movimientos().size(), "el cancelado y el sobrante");
        assertEquals(70, p.movimientos().get(0).saldo(), 1e-9, "el cancelado no mueve el saldo");
        assertEquals(75, p.saldoFinal(), 1e-9);
        assertTrue(ExistenciasServicio.armar(t, 70, 5, null, null, false).descuadre());
        assertEquals(Clase.AJUSTE, Clase.de("AJUSTE: Conteo físico"));
        assertEquals("SB-7", new Movimiento(null, null, Clase.SOBRANTE, "", 7, "", "", 0, 0, 0, true).folioTexto());
    }

    @Test
    void conServidor() throws Exception {
        String host = System.getProperty("sicra.prueba.host");
        assumeTrue(host != null && !host.isBlank(), "sin -Dsicra.prueba.host");
        PoolConexiones.asegurar(host);
        int empresa, almacen;
        try (var c = PoolConexiones.obtenerConexion(); var p = c.prepareStatement("SELECT a.idEmpresa, a.idAlmacen "
                + "FROM inventario_almacen ia JOIN almacenes a ON a.idAlmacen = ia.idAlmacen WHERE ia.Existencia > 0 "
                + "GROUP BY a.idEmpresa, a.idAlmacen ORDER BY COUNT(*) DESC LIMIT 1"); var rs = p.executeQuery()) {
            assumeTrue(rs.next(), "sin inventario");
            empresa = rs.getInt(1);
            almacen = rs.getInt(2);
        }
        ExistenciasServicio s = new ExistenciasServicio();
        List<Existencia> l = s.existencias(empresa, almacen, true);
        assertFalse(l.isEmpty());
        assertTrue(l.stream().allMatch(e -> e.existencia() > 0));
        assertTrue(s.existencias(empresa, almacen, false).size() >= l.size());
        for (Existencia e : l) {
            Kardex k = s.kardex(empresa, almacen, e.idInsumo(), null, null, true);
            assertEquals(e.existencia(), k.existencia(), 1e-6);
            assertEquals(k.existencia(), k.saldoFinal(), 1e-6, e.insumo() + ": el kardex debe terminar en la existencia");
        }
        assertTrue(s.existencias(empresa + 1000, almacen, false).isEmpty(), "otra empresa no ve el almacén");
    }
}
