package mx.sicra.core.cobranza;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Savepoint;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import mx.sicra.core.cobranza.CobranzaServicio.Resultado;
import mx.sicra.core.cosecha.CapturaEmbarque;
import mx.sicra.core.cosecha.CosechaDAO;
import mx.sicra.core.cosecha.CosechaServicio;
import mx.sicra.core.datos.PoolConexiones;
import mx.sicra.core.servicio.ErrorNegocio;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * {@link CobranzaServicio} contra la base LOCAL, todo dentro de una transacción que se revierte (las transacciones del
 * DAO se simulan con puntos de guardado).
 */
class CobranzaServicioTest {

    static final LocalDate HOY = LocalDate.of(2026, 12, 24);

    Connection real;
    Connection simulada;
    CobranzaServicio servicio;
    int idEmbarque;
    int idEmpresa;
    double saldo;
    LocalDate fechaEmbarque;

    @BeforeEach
    void abrir() throws Exception {
        String host = System.getProperty("sicra.prueba.host");
        assumeTrue(host != null && !host.isBlank(), "sin -Dsicra.prueba.host: se omite la prueba con servidor");
        PoolConexiones.asegurar(host);
        real = PoolConexiones.obtenerConexion();
        real.setAutoCommit(false);
        List<Savepoint> puntos = new ArrayList<>();
        simulada = (Connection) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{Connection.class}, (p, m, args) -> {
                    switch (m.getName()) {
                        case "close":
                            return null;
                        case "getAutoCommit":
                            return puntos.isEmpty();
                        case "setAutoCommit":
                            if (!(Boolean) args[0]) {
                                puntos.add(real.setSavepoint());
                            } else if (!puntos.isEmpty()) {
                                puntos.remove(puntos.size() - 1);
                            }
                            return null;
                        case "commit":
                            return null;
                        case "rollback":
                            if (!puntos.isEmpty()) {
                                real.rollback(puntos.get(puntos.size() - 1));
                            }
                            return null;
                        default:
                            try {
                                return m.invoke(real, args);
                            } catch (InvocationTargetException e) {
                                throw e.getCause();
                            }
                    }
                });
        servicio = new CobranzaServicio(new CobranzaDAO(() -> simulada, null));
        try (ResultSet rs = real.createStatement().executeQuery("SELECT idEmbarques, idEmpresa, Saldo, Fecha "
                + "FROM v_embarque_cobranza WHERE NumPagos = 0 AND Saldo > 5000 AND Fecha <= '2026-12-24' "
                + "ORDER BY idEmbarques LIMIT 1")) {
            assumeTrue(rs.next(), "sin embarques pendientes de cobro");
            idEmbarque = rs.getInt(1);
            idEmpresa = rs.getInt(2);
            saldo = rs.getDouble(3);
            fechaEmbarque = rs.getDate(4).toLocalDate();
        }
    }

    @AfterEach
    void revertir() throws Exception {
        if (real != null) {
            real.rollback();
            real.setAutoCommit(true);
            real.close();
        }
    }

    private Pago pago(double importe) {
        return new Pago(0, idEmbarque, fechaEmbarque, MedioPago.TRANSFERENCIA, " spei 123 ", importe, "");
    }

    @Test
    void altaReleeYSinCambios() throws Exception {
        Resultado.Hecho h = assertInstanceOf(Resultado.Hecho.class, servicio.guardar(null, pago(1000.004), HOY));
        assertTrue(h.pago().id() > 0);
        assertEquals(1000.00, h.pago().importe(), 0);
        assertEquals("spei 123", h.pago().referencia());
        CuentaEmbarque c = h.cuenta();
        assertEquals(1, c.pagos().size());
        assertEquals(CalculoCobranza.saldo(saldo, 1000), c.resumen().saldo(), 0);
        assertEquals(EstadoCobro.PARCIAL, c.resumen().estado());
        Pago leido = c.pagos().get(0);
        assertInstanceOf(Resultado.SinCambios.class, servicio.guardar(leido, leido, HOY));
    }

    @Test
    void noRebasaElSaldoNiAlEditar() throws Exception {
        Resultado.ExcedeSaldo x = assertInstanceOf(Resultado.ExcedeSaldo.class,
                servicio.guardar(null, pago(saldo + 1), HOY));
        assertEquals(saldo, x.disponible(), 0);
        assertTrue(servicio.cuenta(idEmbarque).orElseThrow().pagos().isEmpty(), "no debió grabar");
        // liquidar exacto: PAGADO; otro abono ya no cabe
        Resultado.Hecho h = assertInstanceOf(Resultado.Hecho.class, servicio.guardar(null, pago(saldo), HOY));
        assertEquals(EstadoCobro.PAGADO, h.cuenta().resumen().estado());
        assertEquals(0, assertInstanceOf(Resultado.ExcedeSaldo.class, servicio.guardar(null, pago(1), HOY))
                .disponible(), 0);
        // al editar, el importe propio se libera: puede quedarse igual o bajar, no subir
        Pago p = h.cuenta().pagos().get(0);
        assertInstanceOf(Resultado.ExcedeSaldo.class, servicio.guardar(p, p.conImporte(saldo + 1), HOY));
        Resultado.Hecho menos = assertInstanceOf(Resultado.Hecho.class, servicio.guardar(p, p.conImporte(100), HOY));
        assertEquals(EstadoCobro.PARCIAL, menos.cuenta().resumen().estado());
    }

    @Test
    void conflictoYEliminar() throws Exception {
        Pago p = ((Resultado.Hecho) servicio.guardar(null, pago(500), HOY)).cuenta().pagos().get(0);
        real.createStatement().executeUpdate("UPDATE cobranza_embarques SET Importe = 600 WHERE idCobranza = " + p.id());
        Resultado.EnConflicto c = assertInstanceOf(Resultado.EnConflicto.class,
                servicio.guardar(p, p.conImporte(700), HOY));
        assertEquals(600, c.actual().importe(), 0);
        assertInstanceOf(Resultado.EnConflicto.class, servicio.eliminar(p));      // lo leído ya no es lo de la base
        Pago actual = c.actual();
        Resultado.Hecho h = assertInstanceOf(Resultado.Hecho.class, servicio.eliminar(actual));
        assertTrue(h.cuenta().pagos().isEmpty());
        assertEquals(EstadoCobro.PENDIENTE, h.cuenta().resumen().estado());
        assertNull(assertInstanceOf(Resultado.EnConflicto.class, servicio.eliminar(actual)).actual());
    }

    @Test
    void reglas() {
        assertThrows(ErrorNegocio.class, () -> servicio.guardar(null, pago(0), HOY));
        Pago futuro = new Pago(0, idEmbarque, HOY.plusDays(1), MedioPago.EFECTIVO, "", 10, "");
        assertThrows(ErrorNegocio.class, () -> servicio.guardar(null, futuro, HOY));
        Pago largo = new Pago(0, idEmbarque, fechaEmbarque, MedioPago.EFECTIVO, "X".repeat(101), 10, "");
        assertThrows(ErrorNegocio.class, () -> servicio.guardar(null, largo, HOY));
        Pago sinEmbarque = new Pago(0, 999_999_999, fechaEmbarque, MedioPago.EFECTIVO, "", 10, "");
        assertThrows(ErrorNegocio.class, () -> servicio.guardar(null, sinEmbarque, HOY));
        assertTrue(ReglasCobranza.esAnticipo(pago(1).conImporte(1), fechaEmbarque.plusDays(1)));
    }

    @Test
    void cosechaNoBajaElImporteDeLoCobrado() throws Exception {
        servicio.guardar(null, pago(saldo - 100), HOY);           // casi todo cobrado
        CosechaServicio cosecha = new CosechaServicio(new CosechaDAO(() -> simulada, null));
        CapturaEmbarque c = cosecha.captura(idEmbarque).orElseThrow();
        var e = c.embarque();
        var barato = new CapturaEmbarque(new mx.sicra.core.cosecha.Embarque(e.id(), e.fecha(), e.pesoNeto(),
                e.precio() / 2, e.destino(), e.transporte(), e.comprador(), e.chofer(), e.placas(), e.observacion()),
                c.bloques());
        ErrorNegocio err = assertThrows(ErrorNegocio.class, () -> cosecha.guardar(idEmpresa, c, barato));
        assertTrue(err.getMessage().contains("menos de lo cobrado"), err.getMessage());
        var caro = new CapturaEmbarque(new mx.sicra.core.cosecha.Embarque(e.id(), e.fecha(), e.pesoNeto(),
                e.precio() + 1, e.destino(), e.transporte(), e.comprador(), e.chofer(), e.placas(), e.observacion()),
                c.bloques());
        assertInstanceOf(CosechaServicio.Guardado.Hecho.class, cosecha.guardar(idEmpresa, c, caro));
    }
}
