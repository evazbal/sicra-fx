package mx.sicra.core.maquinaria;

import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import mx.sicra.core.datos.ProveedorConexion;

/** {@link LecturasRepositorio} sobre MySQL (V70: UNIQUE por equipo y fecha). */
public class LecturasDAO implements LecturasRepositorio {

    private static final String LECTURA = "SELECT l.idLectura, l.idMaquinaria, l.Fecha, l.LecturaAcumulada "
            + "FROM maquinaria_lectura l ";

    private final ProveedorConexion conexiones;

    public LecturasDAO() {
        this(ProveedorConexion.POOL);
    }

    public LecturasDAO(ProveedorConexion conexiones) {
        this.conexiones = conexiones;
    }

    @Override
    public Map<Integer, List<Lectura>> lecturasDeEmpresa(int idEmpresa) throws SQLException {
        Map<Integer, List<Lectura>> m = new LinkedHashMap<>();
        for (Lectura l : consultar(LECTURA + "JOIN maquinaria m ON m.idMaquinaria = l.idMaquinaria "
                + "WHERE m.idempresa = ? ORDER BY l.idMaquinaria, l.Fecha", idEmpresa)) {
            m.computeIfAbsent(l.idMaquinaria(), k -> new ArrayList<>()).add(l);
        }
        return m;
    }

    @Override
    public List<Lectura> lecturas(int idMaquinaria) throws SQLException {
        return consultar(LECTURA + "WHERE l.idMaquinaria = ? ORDER BY l.Fecha", idMaquinaria);
    }

    @Override
    public Optional<Lectura> lectura(int idLectura) throws SQLException {
        return consultar(LECTURA + "WHERE l.idLectura = ?", idLectura).stream().findFirst();
    }

    private List<Lectura> consultar(String sql, int parametro) throws SQLException {
        List<Lectura> l = new ArrayList<>();
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, parametro);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    l.add(new Lectura(rs.getInt(1), rs.getInt(2), rs.getDate(3).toLocalDate(), rs.getDouble(4)));
                }
            }
        }
        return l;
    }

    @Override
    public void guardar(LocalDate fecha, Map<Integer, Double> porEquipo) throws SQLException {
        try (Connection c = conexiones.abrir()) {
            boolean auto = c.getAutoCommit();
            c.setAutoCommit(false);
            try (PreparedStatement ps = c.prepareStatement("INSERT INTO maquinaria_lectura "
                    + "(idMaquinaria, Fecha, LecturaAcumulada) VALUES (?, ?, ?) AS n "
                    + "ON DUPLICATE KEY UPDATE LecturaAcumulada = n.LecturaAcumulada")) {
                for (var e : porEquipo.entrySet()) {
                    ps.setInt(1, e.getKey());
                    ps.setDate(2, Date.valueOf(fecha));
                    ps.setDouble(3, e.getValue());
                    ps.addBatch();
                }
                ps.executeBatch();
                c.commit();
            } catch (SQLException e) {
                c.rollback();
                throw e;
            } finally {
                c.setAutoCommit(auto);
            }
        }
    }

    @Override
    public void corregir(int idLectura, double valor) throws SQLException {
        actualizar("UPDATE maquinaria_lectura SET LecturaAcumulada = ? WHERE idLectura = ?", valor, idLectura);
    }

    @Override
    public void borrar(int idLectura) throws SQLException {
        try (Connection c = conexiones.abrir();
             PreparedStatement ps = c.prepareStatement("DELETE FROM maquinaria_lectura WHERE idLectura = ?")) {
            ps.setInt(1, idLectura);
            ps.executeUpdate();
        }
    }

    private void actualizar(String sql, double valor, int id) throws SQLException {
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setDouble(1, valor);
            ps.setInt(2, id);
            ps.executeUpdate();
        }
    }
}
