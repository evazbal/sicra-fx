package mx.sicra.core.biobalance.suelo;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import mx.sicra.core.datos.PoolConexiones;
import mx.sicra.core.lotes.RegistroCambios;
import mx.sicra.core.servicio.ErrorNegocio;
import org.junit.jupiter.api.Test;

/** Cálculo y reglas sin base; lecturas contra el servidor de prueba, SIN escribir. */
class SueloServicioTest {

    private static final LocalDate HOY = LocalDate.of(2026, 12, 25);

    private static AnalisisSuelo con(Map<CampoSuelo, Double> v) {
        return new AnalisisSuelo(0, 1, 0, HOY, "Franco", "", v);
    }

    @Test
    void derivadosComoLaFormulaDeSiempre() {
        CalculoSuelo.Cationes c = CalculoSuelo.cationes(10, 2, 0.5, 0.2, 0.1, 0.2);
        assertEquals(13.0, c.cic(), 1e-9);
        assertEquals(10 / 13.0 * 100, c.caPorc(), 1e-9);
        assertEquals(100, c.cicPorc(), 1e-9);
        assertEquals(20, c.caK(), 1e-9);
        assertEquals(4, c.mgK(), 1e-9);
        assertEquals(24, c.caMgK(), 1e-9);
        assertEquals(5, c.caMg(), 1e-9);
        CalculoSuelo.Cationes sinK = CalculoSuelo.cationes(10, 0, 0, 0, 0, 0);
        assertEquals(0, sinK.caK());
        assertEquals(0, sinK.caMg());
        assertEquals(0, CalculoSuelo.cationes(0, 0, 0, 0, 0, 0).cicPorc());
    }

    @Test
    void congruenciaPpmMeq() {
        // 2004 ppm de Ca = 10 meq: congruente; 5 meq: 50 % de diferencia
        assertTrue(CalculoSuelo.congruenciaBases(2004, 10, 0, 0, 0, 0).isEmpty());
        List<String> l = CalculoSuelo.congruenciaBases(2004, 5, 0, 0, 0, 0);
        assertEquals(1, l.size());
        assertTrue(l.get(0).startsWith("Ca:"));
        assertTrue(CalculoSuelo.congruenciaBases(0, 5, 0, 3, 100, 0).isEmpty(), "sin par completo no compara");
    }

    @Test
    void reglas() {
        SueloServicio.validar(con(Map.of(CampoSuelo.PH, 6.5, CampoSuelo.CA_MEQ, 10.0, CampoSuelo.K_MEQ, 0.5)), HOY);
        assertThrows(ErrorNegocio.class, () -> SueloServicio.validar(new AnalisisSuelo(0, 0, 0, HOY, "", "",
                Map.of()), HOY));
        assertThrows(ErrorNegocio.class, () -> SueloServicio.validar(new AnalisisSuelo(0, 1, 0, null, "", "",
                Map.of()), HOY));
        assertThrows(ErrorNegocio.class, () -> SueloServicio.validar(new AnalisisSuelo(0, 1, 0, HOY.plusDays(1),
                "", "", Map.of()), HOY));
        assertThrows(ErrorNegocio.class, () -> SueloServicio.validar(con(Map.of(CampoSuelo.PH, 15.0)), HOY));
        assertThrows(ErrorNegocio.class, () -> SueloServicio.validar(con(Map.of(CampoSuelo.MO, -1.0)), HOY));
        assertThrows(ErrorNegocio.class, () -> SueloServicio.validar(con(Map.of(CampoSuelo.P_BRAY, 10000.0)), HOY));
        ErrorNegocio rel = assertThrows(ErrorNegocio.class, () -> SueloServicio.validar(
                con(Map.of(CampoSuelo.CA_MEQ, 200.0, CampoSuelo.K_MEQ, 0.01)), HOY));
        assertTrue(rel.getMessage().contains("Ca/K"), rel.getMessage());
    }

    @Test
    void conDerivadosCompleta() {
        Map<CampoSuelo, Double> v = new EnumMap<>(CampoSuelo.class);
        v.put(CampoSuelo.CA_MEQ, 8.0);
        v.put(CampoSuelo.MG_MEQ, 2.0);
        AnalisisSuelo a = con(v).conDerivados();
        assertEquals(10, a.valor(CampoSuelo.CIC_MEQ), 1e-9);
        assertEquals(80, a.valor(CampoSuelo.CA_PORC), 1e-9);
        assertEquals(4, a.valor(CampoSuelo.CA_MG), 1e-9);
        assertEquals(0, a.valor(CampoSuelo.CA_K), 1e-9);
    }

    @Test
    void lecturasConServidor() throws Exception {
        String host = System.getProperty("sicra.prueba.host");
        assumeTrue(host != null && !host.isBlank(), "sin -Dsicra.prueba.host");
        PoolConexiones.asegurar(host);
        SueloServicio s = new SueloServicio((t, o, i) -> {
            throw new AssertionError("no debió anotar");
        });
        List<SueloServicio.Resumen> l = s.listar(0);
        assumeTrue(!l.isEmpty(), "sin análisis de suelo");
        AnalisisSuelo a = s.leer(l.get(0).id());
        assertNotNull(a);
        assertEquals(l.get(0).idLote(), a.idLote());
        // lo guardado concuerda con el cálculo único (a dos decimales)
        AnalisisSuelo d = a.conDerivados();
        for (CampoSuelo c : CampoSuelo.values()) {
            if (c.derivado() && c != CampoSuelo.CIC_PORC) {
                assertEquals(d.valor(c), a.valor(c), 0.011, c.name());
            }
        }
        assertThrows(ErrorNegocio.class, () -> new SueloServicio(RegistroCambios.NINGUNO).guardar(
                new AnalisisSuelo(0, 1, 0, LocalDate.now().plusDays(3), "", "", Map.of())));
    }

    /** Actualizar y eliminar en UNA transacción que se deshace (sin altas: no deja huecos en el autoincremento). */
    @Test
    void escriturasSeDeshacen() throws Exception {
        String host = System.getProperty("sicra.prueba.host");
        assumeTrue(host != null && !host.isBlank(), "sin -Dsicra.prueba.host");
        PoolConexiones.asegurar(host);
        try (Connection real = PoolConexiones.obtenerConexion()) {
            real.setAutoCommit(false);
            Connection sinCerrar = (Connection) Proxy.newProxyInstance(Connection.class.getClassLoader(),
                    new Class<?>[]{Connection.class}, (px, m, args) -> "close".equals(m.getName()) ? null
                            : m.invoke(real, args));
            List<String> anotado = new ArrayList<>();
            SueloServicio s = new SueloServicio(() -> sinCerrar, (t, o, i) -> anotado.add(o + " " + i));
            try {
                List<SueloServicio.Resumen> l = s.listar(0);
                assumeTrue(!l.isEmpty(), "sin análisis de suelo");
                AnalisisSuelo a = s.leer(l.get(0).id());
                int cicloLote;
                try (PreparedStatement p = real.prepareStatement("SELECT idCiclo FROM lotes WHERE idLote = ?")) {
                    p.setInt(1, a.idLote());
                    try (ResultSet rs = p.executeQuery()) {
                        rs.next();
                        cicloLote = rs.getInt(1);
                    }
                }
                AnalisisSuelo g = s.guardar(new AnalisisSuelo(a.id(), a.idLote(), a.idCiclo(), a.fecha(),
                        a.claseTextural(), a.observaciones() + " (prueba)", a.valores()));
                assertEquals(cicloLote, g.idCiclo(), "el ciclo es el del lote");
                AnalisisSuelo r = s.leer(a.id());
                assertEquals(cicloLote, r.idCiclo());
                assertTrue(r.observaciones().endsWith("(prueba)"));
                if (SueloServicio.usadoPor(sinCerrar, a.id()) == null) {
                    s.eliminar(a.id());
                    assertEquals(null, s.leer(a.id()));
                } else {
                    assertThrows(ErrorNegocio.class, () -> s.eliminar(a.id()));
                }
                assertTrue(anotado.get(0).startsWith("UPDATE"), anotado.toString());
            } finally {
                real.rollback();
                real.setAutoCommit(true);
            }
        }
    }
}
