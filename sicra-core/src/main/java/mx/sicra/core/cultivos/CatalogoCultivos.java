package mx.sicra.core.cultivos;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import mx.sicra.core.datos.ProveedorConexion;

/** Lectura del catálogo de cultivos, para combos y validaciones de los módulos multicultivo. */
public class CatalogoCultivos {

    private final ProveedorConexion conexiones;

    public CatalogoCultivos() {
        this(ProveedorConexion.POOL);
    }

    public CatalogoCultivos(ProveedorConexion conexiones) {
        this.conexiones = conexiones;
    }

    /** Cultivos activos, por nombre. */
    public List<Cultivo> activos() throws SQLException {
        try (Connection c = conexiones.abrir();
             PreparedStatement ps = c.prepareStatement(
                     "SELECT idCultivo, Nombre, RequiereTipoPlanta FROM cat_cultivo WHERE Activo = 1 ORDER BY Nombre");
             ResultSet rs = ps.executeQuery()) {
            List<Cultivo> l = new ArrayList<>();
            while (rs.next()) {
                l.add(new Cultivo(rs.getInt(1), rs.getString(2), rs.getInt(3) == 1));
            }
            return l;
        }
    }
}
