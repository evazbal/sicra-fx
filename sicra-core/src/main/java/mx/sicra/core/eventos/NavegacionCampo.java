package mx.sicra.core.eventos;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import mx.sicra.core.datos.ProveedorConexion;

/** Predios y lotes para elegir dónde se capturan las actividades (las melgas: {@code MelgasSeleccionServicio}). */
public class NavegacionCampo {

    private final ProveedorConexion conexiones;

    public NavegacionCampo() {
        this(ProveedorConexion.POOL);
    }

    public NavegacionCampo(ProveedorConexion conexiones) {
        this.conexiones = conexiones;
    }

    public List<PredioCampo> predios(int idEmpresa) throws SQLException {
        List<PredioCampo> l = new ArrayList<>();
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(
                "SELECT idPredio, NombrePredio FROM predios WHERE idEmpresa = ? ORDER BY NombrePredio")) {
            ps.setInt(1, idEmpresa);
            try (ResultSet r = ps.executeQuery()) {
                while (r.next()) {
                    l.add(new PredioCampo(r.getInt(1), r.getString(2)));
                }
            }
        }
        return l;
    }

    /** Lotes del predio: activos primero, luego por nombre. Sin cultivo se asume inducción y melgas (como Swing). */
    public List<LoteCampo> lotes(int idPredio) throws SQLException {
        List<LoteCampo> l = new ArrayList<>();
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(
                "SELECT l.idLote, l.idPredio, l.NombreLote, l.Ciclo, l.StatusActivo = 1, IFNULL(cc.Nombre, ''), "
                + "IFNULL(cg.UsaInduccionFloral, 1), IFNULL(cg.SeSubdivideEnMelgas, 1), IFNULL(l.idProgNut, 0), "
                + "IFNULL(p.NombrePrograma, ''), IFNULL(p.Ciclo, '') FROM lotes l "
                + "LEFT JOIN cat_cultivo cc ON cc.idCultivo = l.idCultivo "
                + "LEFT JOIN cat_grupo_cultivo cg ON cg.idGrupoCultivo = cc.idGrupoCultivo "
                + "LEFT JOIN prognut p ON p.idProgNut = l.idProgNut "
                + "WHERE l.idPredio = ? ORDER BY l.StatusActivo DESC, l.NombreLote")) {
            ps.setInt(1, idPredio);
            try (ResultSet r = ps.executeQuery()) {
                while (r.next()) {
                    l.add(new LoteCampo(r.getInt(1), r.getInt(2), r.getString(3), r.getString(4), r.getBoolean(5),
                            r.getString(6), r.getBoolean(7), r.getBoolean(8), r.getInt(9), r.getString(10),
                            r.getString(11)));
                }
            }
        }
        return l;
    }
}
