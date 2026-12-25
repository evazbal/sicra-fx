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
import mx.sicra.core.datos.PoolConexiones;
import mx.sicra.core.lotes.RegistroCambios;
import mx.sicra.core.servicio.ErrorNegocio;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Contra el servidor de prueba, SIN escribir: lecturas, previsualización y las reglas que se revisan antes de guardar
 * (nombre vacío o repetido, desactivar con existencia, ajuste sin justificación o negativo, ajuste sin diferencias).
 */
class AlmacenesYAjustesTest {

    AlmacenesServicio almacenes;
    AjustesServicio ajustes;
    int empresa;
    FichaAlmacen conExistencia;

    @BeforeEach
    void abrir() throws Exception {
        String host = System.getProperty("sicra.prueba.host");
        assumeTrue(host != null && !host.isBlank(), "sin -Dsicra.prueba.host: se omite la prueba con servidor");
        PoolConexiones.asegurar(host);
        RegistroCambios nada = (t, o, i) -> {
            throw new AssertionError("no debió anotar: " + t + " " + o + " " + i);
        };
        almacenes = new AlmacenesServicio(nada);
        ajustes = new AjustesServicio(nada);
        try (Connection c = PoolConexiones.obtenerConexion(); PreparedStatement p = c.prepareStatement(
                "SELECT a.idEmpresa FROM almacenes a JOIN inventario_almacen ia ON ia.idAlmacen = a.idAlmacen "
                + "WHERE ia.Existencia > 0 LIMIT 1"); ResultSet rs = p.executeQuery()) {
            empresa = rs.next() ? rs.getInt(1) : 0;
        }
        assumeTrue(empresa > 0, "sin almacén con existencia");
        conExistencia = almacenes.listar(empresa).stream().filter(a -> a.insumosConExistencia() > 0).findFirst()
                .orElseThrow();
    }

    @Test
    void reglasDeAlmacenes() throws Exception {
        List<FichaAlmacen> l = almacenes.listar(empresa);
        assertFalse(l.isEmpty());
        assertTrue(almacenes.activos(empresa).stream().allMatch(FichaAlmacen::activo));
        assertThrows(ErrorNegocio.class, () -> almacenes.guardar(empresa, 0, "  ", "", true));
        assertThrows(ErrorNegocio.class, () -> almacenes.guardar(empresa, 0, "x".repeat(81), "", true));
        ErrorNegocio rep = assertThrows(ErrorNegocio.class,
                () -> almacenes.guardar(empresa, 0, " " + conExistencia.nombre().toLowerCase() + " ", "", true));
        assertTrue(rep.getMessage().contains("Ya existe"));
        ErrorNegocio des = assertThrows(ErrorNegocio.class,
                () -> almacenes.cambiarActivo(empresa, conExistencia.id(), false));
        assertTrue(des.getMessage().contains("todavía tiene existencia"));
        assertThrows(ErrorNegocio.class, () -> almacenes.guardar(empresa, conExistencia.id(), conExistencia.nombre(),
                conExistencia.ubicacion(), false));
    }

    @Test
    void ajusteCalculaContraLaExistenciaActual() throws Exception {
        List<AjustesServicio.LineaConteo> hoja = ajustes.hojaDeConteo(conExistencia.id());
        AjustesServicio.LineaConteo x = hoja.stream().filter(h -> h.existencia() > 0).findFirst().orElseThrow();
        double e = x.existencia();
        int alm = conExistencia.id();
        assertTrue(ajustes.previsualizar(alm, List.of(new AjustesServicio.Conteo(x.idInsumo(), e, e))).isEmpty());
        List<AjustesServicio.Diferencia> d = ajustes.previsualizar(alm,
                List.of(new AjustesServicio.Conteo(x.idInsumo(), e, e + 1)));
        assertEquals(1, d.size());
        assertEquals(1, d.get(0).diferencia(), 1e-6);
        assertFalse(d.get(0).cambioDesdeConteo());
        // la hoja se abrió con otra existencia: la diferencia sigue siendo contra la actual, y se avisa
        d = ajustes.previsualizar(alm, List.of(new AjustesServicio.Conteo(x.idInsumo(), e + 10, e + 1)));
        assertEquals(1, d.get(0).diferencia(), 1e-6);
        assertTrue(d.get(0).cambioDesdeConteo());
        assertEquals(e, ajustes.insumo(alm, x.idInsumo()).existencia(), 1e-6);

        List<AjustesServicio.Conteo> igual = List.of(new AjustesServicio.Conteo(x.idInsumo(), e, e));
        assertThrows(ErrorNegocio.class, () -> ajustes.procesar(empresa, alm, LocalDate.now(), "Conteo físico", " ",
                0, igual));
        assertThrows(ErrorNegocio.class, () -> ajustes.procesar(empresa, alm, LocalDate.now(), "Conteo físico", "x",
                0, List.of(new AjustesServicio.Conteo(x.idInsumo(), e, -1))));
        // sin diferencias no guarda nada (folio 0) ni anota en la bitácora
        assertEquals(0, ajustes.procesar(empresa, alm, LocalDate.now(), "Conteo físico", "prueba", 0, igual).idAjuste());
        for (AjustesServicio.AjusteHecho h : ajustes.historial(alm, null, null)) {
            assertEquals(h.insumos(), ajustes.detalle(h.id()).size(), "detalle del ajuste " + h.id());
        }
    }
}
