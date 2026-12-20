package mx.sicra.core.aplicaciones;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.List;
import mx.sicra.core.datos.PoolConexiones;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** {@link AplicacionesSeleccionDAO} contra un servidor real, SOLO con {@code -Dsicra.prueba.host=<host>}. Solo lee. */
class AplicacionesSeleccionDAOTest {

    AplicacionesSeleccionDAO dao;

    @BeforeEach
    void abrir() {
        String host = System.getProperty("sicra.prueba.host");
        assumeTrue(host != null && !host.isBlank(), "sin -Dsicra.prueba.host: se omite la prueba con servidor");
        PoolConexiones.asegurar(host);
        dao = new AplicacionesSeleccionDAO();
    }

    @AfterEach
    void cerrar() {
        PoolConexiones.cerrar();
    }

    /** El costo de la lista = Σ importes del detalle, aun con insumos que tienen dos precios en su última fecha. */
    @Test
    void costoCuadraConElDetalleYUnSoloPrecio() throws Exception {
        int idPrograma = 0;
        try (Connection c = PoolConexiones.obtenerConexion(); Statement s = c.createStatement();
             ResultSet r = s.executeQuery("SELECT a.idPrograma FROM aplicaciones a JOIN aplicaciones_detalles d "
                     + "ON d.idAplicaciones = a.idAplicaciones JOIN (SELECT idInsumos, fecha FROM precioinsumos "
                     + "GROUP BY idInsumos, fecha HAVING COUNT(*) > 1) x ON x.idInsumos = d.idInsumos LIMIT 1")) {
            if (r.next()) {
                idPrograma = r.getInt(1);
            }
        }
        if (idPrograma == 0) {   // sin precios repetidos: cualquier programa
            try (Connection c = PoolConexiones.obtenerConexion(); Statement s = c.createStatement();
                 ResultSet r = s.executeQuery("SELECT idPrograma FROM aplicaciones LIMIT 1")) {
                assumeTrue(r.next(), "base sin aplicaciones");
                idPrograma = r.getInt(1);
            }
        }
        List<AplicacionElegible> l = dao.listar(idPrograma);
        assumeTrue(!l.isEmpty());
        for (AplicacionElegible a : l) {
            List<InsumoDeAplicacion> d = dao.insumos(a.id());
            assertEquals(d.size(), a.insumos(), "insumos de " + a.id());
            assertEquals(d.stream().filter(i -> i.precio() == null).count(), a.sinPrecio());
            assertEquals(d.stream().mapToDouble(InsumoDeAplicacion::importe).sum(), a.costo(), 0.01, "costo de " + a.id());
        }
    }
}
