package mx.sicra.core.biobalance.foliar;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import mx.sicra.core.datos.PoolConexiones;
import mx.sicra.core.servicio.ErrorNegocio;
import org.junit.jupiter.api.Test;

/** Reglas sin base; lecturas y escrituras (en transacción que se deshace, sin altas) contra el servidor de prueba. */
class FoliarServicioTest {

    private static final LocalDate HOY = LocalDate.of(2026, 12, 25);

    private static AnalisisFoliar con(Map<CampoFoliar, Double> v) {
        return new AnalisisFoliar(0, 1, 0, HOY, "Crecimiento Vegetativo", 1, "M-1", "", v);
    }

    @Test
    void reglas() {
        FoliarServicio.validar(con(Map.of(CampoFoliar.N, 1.6, CampoFoliar.FE, 120.0)), HOY);
        assertThrows(ErrorNegocio.class, () -> FoliarServicio.validar(new AnalisisFoliar(0, 0, 0, HOY, "", 1, "", "",
                Map.of()), HOY));
        assertThrows(ErrorNegocio.class, () -> FoliarServicio.validar(new AnalisisFoliar(0, 1, 0, HOY.plusDays(1), "",
                1, "", "", Map.of()), HOY));
        assertThrows(ErrorNegocio.class, () -> FoliarServicio.validar(new AnalisisFoliar(0, 1, 0, HOY, "", 0, "", "",
                Map.of()), HOY), "sin fuente");
        assertThrows(ErrorNegocio.class, () -> FoliarServicio.validar(con(Map.of(CampoFoliar.N, 250.0)), HOY));
        assertThrows(ErrorNegocio.class, () -> FoliarServicio.validar(con(Map.of(CampoFoliar.ZN, -1.0)), HOY));
        assertThrows(ErrorNegocio.class, () -> FoliarServicio.validar(con(Map.of(CampoFoliar.B, 10000.0)), HOY));
    }

    @Test
    void reglasEcp() {
        LecturaEcp ok = new LecturaEcp(0, 1, 0, HOY, null, 900.0, null, null, null, null, "Cardy", "");
        FoliarServicio.validarEcp(ok, HOY);
        assertThrows(ErrorNegocio.class, () -> FoliarServicio.validarEcp(new LecturaEcp(0, 1, 0, HOY, null, null,
                null, null, null, null, "", ""), HOY), "sin analitos");
        assertThrows(ErrorNegocio.class, () -> FoliarServicio.validarEcp(new LecturaEcp(0, 1, 0, null, null, 1.0,
                null, null, null, null, "", ""), HOY));
        assertThrows(ErrorNegocio.class, () -> FoliarServicio.validarEcp(new LecturaEcp(0, 1, 0, HOY.plusDays(2), null,
                1.0, null, null, null, null, "", ""), HOY));
        assertThrows(ErrorNegocio.class, () -> FoliarServicio.validarEcp(new LecturaEcp(0, 1, 0, HOY, null, -3.0,
                null, null, null, null, "", ""), HOY));
        assertThrows(ErrorNegocio.class, () -> FoliarServicio.validarEcp(new LecturaEcp(0, 1, 0, HOY, null, 1.0,
                null, null, null, null, "x".repeat(41), ""), HOY));
        assertEquals(45, FoliarServicio.dds(HOY.minusDays(45), HOY));
        assertNull(FoliarServicio.dds(null, HOY));
        assertEquals("s/siembra", ok.ddsTexto());
    }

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
            FoliarServicio s = new FoliarServicio(() -> sinCerrar, (t, o, i) -> anotado.add(t + " " + o + " " + i));
            try {
                List<FoliarServicio.Resumen> l = s.listar(0);
                assumeTrue(!l.isEmpty(), "sin análisis foliares");
                AnalisisFoliar a = s.leer(l.get(0).id());
                assertNotNull(a);
                AnalisisFoliar g = s.guardar(new AnalisisFoliar(a.id(), a.idLote(), 0, a.fecha(), a.etapa(),
                        a.idFuente(), a.identificacion(), a.observaciones() + " (prueba)", a.valores()));
                assertEquals(a.idCiclo(), g.idCiclo(), "el ciclo del lote (la Swing ya lo guardaba bien)");
                assertTrue(s.leer(a.id()).observaciones().endsWith("(prueba)"));
                // fuente de otro cultivo: se rechaza
                List<FoliarServicio.Fuente> fuentes = s.fuentes(999_999);
                assertTrue(fuentes.isEmpty());
                // eliminar: bloqueado si tiene interpretaciones; si no, se borra
                try {
                    s.eliminar(a.id());
                    assertNull(s.leer(a.id()));
                } catch (ErrorNegocio e) {
                    assertTrue(e.getMessage().contains("interpretaci"), e.getMessage());
                }
                // ECP en lote que no es del grupo: se rechaza (no inserta)
                FoliarServicio.LoteCiclo noEcp = null;
                for (FoliarServicio.LoteCiclo lc : s.lotes(8)) {
                    if (!lc.aplicaEcp()) {
                        noEcp = lc;
                        break;
                    }
                }
                if (noEcp != null) {
                    FoliarServicio.LoteCiclo x = noEcp;
                    assertThrows(ErrorNegocio.class, () -> s.agregarEcp(new LecturaEcp(0, x.idLote(), 0,
                            LocalDate.now(), null, 800.0, null, null, null, null, "", "")));
                    assertTrue(s.lecturasEcp(x.idLote(), x.idCiclo()).stream().allMatch(e -> e.idLote() == x.idLote()));
                }
                assertTrue(anotado.get(0).startsWith("bio_analisis_foliar UPDATE"), anotado.toString());
            } finally {
                real.rollback();
                real.setAutoCommit(true);
            }
        }
    }
}
