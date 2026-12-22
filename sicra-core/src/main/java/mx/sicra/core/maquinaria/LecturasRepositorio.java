package mx.sicra.core.maquinaria;

import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Acceso a {@code maquinaria_lectura}. */
public interface LecturasRepositorio {

    /** Lecturas de todos los equipos de la empresa, por equipo. */
    Map<Integer, List<Lectura>> lecturasDeEmpresa(int idEmpresa) throws SQLException;

    List<Lectura> lecturas(int idMaquinaria) throws SQLException;

    Optional<Lectura> lectura(int idLectura) throws SQLException;

    /** Guarda (o corrige la del mismo día) las lecturas de {@code fecha}, TODAS o ninguna. */
    void guardar(LocalDate fecha, Map<Integer, Double> porEquipo) throws SQLException;

    void corregir(int idLectura, double valor) throws SQLException;

    void borrar(int idLectura) throws SQLException;
}
