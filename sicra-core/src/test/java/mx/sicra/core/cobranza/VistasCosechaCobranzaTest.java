package mx.sicra.core.cobranza;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.HashMap;
import java.util.Map;
import mx.sicra.core.cosecha.CalculoCosecha;
import mx.sicra.core.datos.PoolConexiones;
import org.junit.jupiter.api.Test;

/**
 * Fuente única: las vistas de V249 ({@code v_embarque_piezas}, {@code v_cosecha_bloque}, {@code v_embarque_cobranza})
 * y las fórmulas en Java ({@link CalculoCosecha}, {@link CalculoCobranza}) deben dar lo mismo con TODOS los datos de
 * la base local. Solo lectura.
 */
class VistasCosechaCobranzaTest {

    private static Connection conexion() throws Exception {
        String host = System.getProperty("sicra.prueba.host");
        assumeTrue(host != null && !host.isBlank(), "sin -Dsicra.prueba.host: se omite la prueba con servidor");
        PoolConexiones.asegurar(host);
        return PoolConexiones.obtenerConexion();
    }

    private static void cerca(double esperado, double real, String que) {
        assertEquals(esperado, real, 1e-9 * Math.max(1, Math.abs(esperado)), que);
    }

    @Test
    void bloquesIgualQueCalculoCosecha() throws Exception {
        try (Connection c = conexion(); Statement s = c.createStatement()) {
            // piezas por embarque desde los datos crudos, con la fórmula de Java
            Map<Integer, Double> piezasEmb = new HashMap<>();
            try (ResultSet r = s.executeQuery("SELECT idEmbarques, NoEstibas, AltoEstiba, FrutaXTendido FROM cosechadetalle")) {
                while (r.next()) {
                    piezasEmb.merge(r.getInt(1), CalculoCosecha.piezas(r.getDouble(2), r.getDouble(3), r.getInt(4)),
                            Double::sum);
                }
            }
            try (ResultSet r = s.executeQuery("SELECT idEmbarques, Piezas FROM v_embarque_piezas")) {
                while (r.next()) {
                    cerca(piezasEmb.get(r.getInt(1)), r.getDouble(2), "piezas del embarque " + r.getInt(1));
                }
            }
            int n = 0;
            try (ResultSet r = s.executeQuery("SELECT b.idCosechaDetalle, b.idEmbarques, cd.NoEstibas, cd.AltoEstiba, "
                    + "cd.FrutaXTendido, e.PesoNeto, e.PrecioVenta, b.Piezas, b.PiezasEmbarque, b.PesoPromedio, b.Kg, "
                    + "b.Importe FROM v_cosecha_bloque b JOIN cosechadetalle cd USING (idCosechaDetalle) "
                    + "JOIN embarques e ON e.idEmbarques = b.idEmbarques")) {
                while (r.next()) {
                    String que = "bloque " + r.getInt(1);
                    double piezas = CalculoCosecha.piezas(r.getDouble(3), r.getDouble(4), r.getInt(5));
                    double total = piezasEmb.get(r.getInt(2));
                    double peso = r.getDouble(6);
                    double precio = r.getDouble(7);
                    cerca(piezas, r.getDouble(8), que + " piezas");
                    cerca(total, r.getDouble(9), que + " piezas del embarque");
                    if (total > 0) {
                        cerca(CalculoCosecha.pesoPromedio(peso, total), r.getDouble(10), que + " peso promedio");
                        cerca(CalculoCosecha.kgDeBloque(peso, piezas, total), r.getDouble(11), que + " kg");
                        cerca(CalculoCosecha.importeDeBloque(peso, precio, piezas, total), r.getDouble(12), que + " importe");
                    }
                    n++;
                }
            }
            assertTrue(n > 0, "sin bloques de cosecha en la base local");
        }
    }

    @Test
    void embarquesIgualQueCalculoCobranza() throws Exception {
        try (Connection c = conexion(); Statement s = c.createStatement();
                ResultSet r = s.executeQuery("SELECT v.idEmbarques, e.PesoNeto, e.PrecioVenta, "
                        + "(SELECT COALESCE(SUM(Importe), 0) FROM cobranza_embarques x WHERE x.idEmbarques = e.idEmbarques), "
                        + "v.Facturado, v.Cobrado, v.Saldo, v.Estado FROM v_embarque_cobranza v "
                        + "JOIN embarques e ON e.idEmbarques = v.idEmbarques")) {
            int n = 0;
            while (r.next()) {
                String que = "embarque " + r.getInt(1);
                double facturado = CalculoCobranza.facturado(r.getDouble(2), r.getDouble(3));
                double cobrado = r.getDouble(4);
                assertEquals(facturado, r.getDouble(5), 0, que + " facturado");
                assertEquals(cobrado, r.getDouble(6), 0, que + " cobrado");
                assertEquals(CalculoCobranza.saldo(facturado, cobrado), r.getDouble(7), 0, que + " saldo");
                assertEquals(CalculoCobranza.estado(facturado, cobrado), EstadoCobro.de(r.getString(8)), que + " estado");
                n++;
            }
            assertTrue(n > 0, "sin embarques en la base local");
        }
    }
}
