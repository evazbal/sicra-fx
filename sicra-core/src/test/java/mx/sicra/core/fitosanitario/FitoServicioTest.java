package mx.sicra.core.fitosanitario;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Savepoint;
import java.util.ArrayList;
import java.util.List;
import mx.sicra.core.datos.PoolConexiones;
import mx.sicra.core.fitosanitario.FitoServicio.Guardado;
import mx.sicra.core.fitosanitario.PaqueteCatalogo.AgenteBundle;
import mx.sicra.core.fitosanitario.PaqueteCatalogo.BundleCatalogo;
import mx.sicra.core.fitosanitario.PaqueteCatalogo.FichaBundle;
import mx.sicra.core.fitosanitario.PaqueteCatalogo.PredispBundle;
import mx.sicra.core.fitosanitario.PaqueteCatalogo.UmbralBundle;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * {@link FitoServicio} y la fusión del catálogo contra la base LOCAL, todo dentro de una transacción que se revierte.
 * La conexión de prueba simula las transacciones del DAO con puntos de guardado: un «rollback» del servicio regresa al
 * punto, sin soltar la transacción de la prueba.
 */
class FitoServicioTest {

    Connection real;
    FitoServicio servicio;
    FitoDAO dao;
    int idCultivo;
    String cultivo;

    @BeforeEach
    void abrir() throws Exception {
        String host = System.getProperty("sicra.prueba.host");
        assumeTrue(host != null && !host.isBlank(), "sin -Dsicra.prueba.host: se omite la prueba con servidor");
        PoolConexiones.asegurar(host);
        real = PoolConexiones.obtenerConexion();
        real.setAutoCommit(false);
        List<Savepoint> puntos = new ArrayList<>();
        Connection simulada = (Connection) Proxy.newProxyInstance(getClass().getClassLoader(),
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
        dao = new FitoDAO(() -> simulada);
        servicio = new FitoServicio(dao);
        var cultivos = dao.cultivos();
        assumeTrue(!cultivos.isEmpty(), "sin cultivos");
        idCultivo = cultivos.keySet().iterator().next();
        cultivo = cultivos.get(idCultivo);
    }

    @AfterEach
    void revertir() throws Exception {
        if (real != null) {
            real.rollback();
            real.setAutoCommit(true);
            real.close();
        }
        PoolConexiones.cerrar();
    }

    private int cuenta(String sql) throws Exception {
        try (ResultSet rs = real.createStatement().executeQuery(sql)) {
            return rs.next() ? rs.getInt(1) : 0;
        }
    }

    private CapturaFito nueva(String nombre, List<Relacion> rel) {
        Agente a = new Agente(0, nombre, "Prueba " + nombre + " Fito", "", TipoAgente.ENFERMEDAD, "", "", "",
                "hongo", false, "", "", true, null);
        Ficha f = Ficha.vacia(0, idCultivo, cultivo).conHijos(
                List.of(new Umbral(null, "", ">=", 2.5, "plantas con síntoma", "")),
                List.of(new Control("Fosetil-Al", "FRAC", "P07", "2.5 kg/ha", "preventivo", null, 7, 24, ""),
                        new Control("", "", "", "", "", null, null, null, "")),
                List.of(new Predisposicion("EXCESO_HUMEDAD", "ALTO", "suelo pesado")));
        return new CapturaFito(a, f, rel);
    }

    /** Alta completa en una sola operación; lo leído es igual a lo capturado (sin el renglón vacío). */
    @Test
    void altaCompletaYReleida() throws Exception {
        Guardado g = servicio.guardar(null, nueva("ZZ Phytophthora prueba", List.of()));
        CapturaFito c = assertInstanceOf(Guardado.Hecho.class, g).captura();
        assertTrue(c.agente().id() > 0);
        assertTrue(c.ficha().id() > 0);
        assertEquals(1, c.ficha().controles().size());
        assertEquals("FRAC", c.ficha().controles().get(0).sistema());
        assertEquals(2.5, c.ficha().umbrales().get(0).valor());
        assertEquals("suelo pesado", c.ficha().predisposiciones().get(0).notas());
        CapturaFito otra = servicio.captura(c.agente().id(), idCultivo, cultivo);
        assertTrue(otra.mismoContenido(c));
        assertEquals(cuenta("SELECT COUNT(*) FROM fito_ficha"),
                dao.fichasPorCultivo().values().stream().mapToInt(Integer::intValue).sum());
        int inicial = servicio.cultivoInicial(dao.cultivos().keySet());
        assertTrue(dao.fichasPorCultivo().getOrDefault(inicial, 0) >= dao.fichasPorCultivo().getOrDefault(idCultivo, 0));
        // guardar lo mismo: sin cambios, nada se escribe
        assertInstanceOf(Guardado.SinCambios.class, servicio.guardar(otra, otra));
    }

    /** Si falla una parte (relación con un agente que no existe), no queda NADA grabado. */
    @Test
    void siFallaUnaParteNoQuedaNada() throws Exception {
        int antes = cuenta("SELECT COUNT(*) FROM fito_agente");
        assertThrows(Exception.class, () -> servicio.guardar(null,
                nueva("ZZ Agente a medias", List.of(new Relacion(999_999_999, "fantasma", "VECTOR_DE", "")))));
        assertEquals(antes, cuenta("SELECT COUNT(*) FROM fito_agente"));
        assertEquals(0, cuenta("SELECT COUNT(*) FROM fito_agente WHERE nombreComun = 'ZZ Agente a medias'"));
    }

    /** Lo cambiado por otro entre la lectura y el guardado no se pisa. */
    @Test
    void cambioDeOtroNoSePisa() throws Exception {
        CapturaFito c = ((Guardado.Hecho) servicio.guardar(null, nueva("ZZ Conflicto", List.of()))).captura();
        // otro equipo cambia la ficha
        real.createStatement().executeUpdate("UPDATE fito_ficha SET danoSintomas = 'lo escribió otro' WHERE idFicha = "
                + c.ficha().id());
        Ficha mia = new Ficha(c.ficha().id(), c.agente().id(), idCultivo, cultivo, "CLAVE", "", "", "", "", "", "",
                "mi texto", "", "", "", "", "", "", "", "", "", "", 1, null, null, c.ficha().umbrales(),
                c.ficha().controles(), c.ficha().predisposiciones());
        Guardado g = servicio.guardar(c, new CapturaFito(c.agente(), mia, List.of()));
        CapturaFito actual = assertInstanceOf(Guardado.EnConflicto.class, g).actual();
        assertEquals("lo escribió otro", actual.ficha().danoSintomas());
        assertEquals(1, cuenta("SELECT COUNT(*) FROM fito_ficha WHERE danoSintomas = 'lo escribió otro' AND idFicha = "
                + c.ficha().id()));
    }

    /** Editar un agente y ficha del catálogo los marca «modificado localmente»; guardar sin cambios no. */
    @Test
    void editarDelCatalogoLoMarcaLocal() throws Exception {
        CapturaFito c = ((Guardado.Hecho) servicio.guardar(null, nueva("ZZ Del catálogo", List.of()))).captura();
        dao.catalogoAgente(c.agente().id(), new Catalogo("zz-del-catalogo", Catalogo.SICRA, 3, false));
        dao.catalogoFicha(c.ficha().id(), new Catalogo(null, Catalogo.SICRA, 3, false));
        CapturaFito leida = servicio.captura(c.agente().id(), idCultivo, cultivo);
        servicio.guardar(leida, leida);
        assertFalse(dao.agente(c.agente().id()).orElseThrow().catalogo().modificadoLocal());
        Ficha f = leida.ficha();
        Ficha cambiada = new Ficha(f.id(), f.idAgente(), f.idCultivo(), f.cultivo(), f.estatusZona(),
                f.potencialDano(), f.potencialDanoNota(), f.unidadMonitoreo(), f.estado(), f.origen(), f.autorFicha(),
                "síntoma nuevo", f.condicionesFavorables(), f.monitoreoMetodo(), f.manejoCultural(),
                f.manejoBiologico(), f.manejoEtologicoFisico(), f.manejoGenetico(), f.manejoResistencia(),
                f.relacionNutricional(), f.referencias(), f.notasLocales(), f.version(), f.fechaRevision(),
                f.catalogo(), f.umbrales(), f.controles(), f.predisposiciones());
        CapturaFito g = ((Guardado.Hecho) servicio.guardar(leida,
                new CapturaFito(leida.agente(), cambiada, leida.relaciones()))).captura();
        assertTrue(g.ficha().catalogo().modificadoLocal(), "ficha marcada");
        assertFalse(g.agente().catalogo().modificadoLocal(), "el agente no cambió");
        assertEquals(3, g.ficha().catalogo().version(), "conserva la versión del catálogo");
    }

    /** La fusión agrega, luego respeta lo editado aquí y actualiza lo que no se tocó. */
    @Test
    void fusionDelCatalogo() throws Exception {
        BundleCatalogo b = new BundleCatalogo();
        b.version = 900;
        AgenteBundle ab = new AgenteBundle();
        ab.claveCatalogo = "zz-prueba-fusion";
        ab.nombreComun = "ZZ Fusión";
        ab.nombreCientifico = "Zz fusionis";
        ab.tipoAgente = "PLAGA";
        FichaBundle fb = new FichaBundle();
        fb.cultivoNombre = cultivo;
        fb.danoSintomas = "versión 900";
        UmbralBundle ub = new UmbralBundle();
        ub.umbralTexto = "1 por planta";
        fb.umbrales.add(ub);
        PredispBundle pb = new PredispBundle();
        pb.factor = "N_ALTO";
        pb.nivel = "ALTO";
        pb.notas = "brotes tiernos";
        fb.predisposiciones.add(pb);
        ab.fichas.add(fb);
        b.agentes.add(ab);

        assertTrue(CatalogoFito.fusionar(dao, b).mensaje().contains("1 nuevas"));
        Agente a = dao.agentePorClave("zz-prueba-fusion").orElseThrow();
        Ficha f = dao.ficha(a.id(), idCultivo).orElseThrow();
        assertEquals("brotes tiernos", f.predisposiciones().get(0).notas(), "las notas llegan (antes se perdían)");
        assertEquals(900, f.catalogo().version());
        // misma versión: nada cambia
        assertTrue(CatalogoFito.fusionar(dao, b).mensaje().contains("0 nuevas, 0 actualizadas, 0 respetadas"));
        // versión mayor sin edición local: se actualiza
        b.version = 901;
        fb.danoSintomas = "versión 901";
        assertTrue(CatalogoFito.fusionar(dao, b).mensaje().contains("1 actualizadas"));
        assertEquals("versión 901", dao.ficha(a.id(), idCultivo).orElseThrow().danoSintomas());
        // editada aquí: se respeta
        dao.catalogoFicha(f.id(), new Catalogo(null, Catalogo.SICRA, 901, true));
        b.version = 902;
        fb.danoSintomas = "versión 902";
        assertTrue(CatalogoFito.fusionar(dao, b).mensaje().contains("1 respetadas"));
        assertEquals("versión 901", dao.ficha(a.id(), idCultivo).orElseThrow().danoSintomas());
    }

    /** Un paquete sin firma válida se rechaza sin tocar la base. */
    @Test
    void sinFirmaNoTocaLaBase() throws Exception {
        FitoRepositorio nadie = (FitoRepositorio) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{FitoRepositorio.class}, (p, m, args) -> {
                    throw new AssertionError("no debió tocar la base: " + m.getName());
                });
        CatalogoFito cat = new CatalogoFito(nadie, mx.sicra.core.config.ConfigSiCRA.predeterminada(), () -> "");
        String falso = "{\"version\":5,\"payloadB64\":\"e30=\",\"firmaB64\":\"AAAA\"}";
        CatalogoFito.Resultado r = cat.fusionar(falso.getBytes());
        assertFalse(r.ok());
        assertTrue(r.mensaje().contains("Firma inválida"));
    }
}
