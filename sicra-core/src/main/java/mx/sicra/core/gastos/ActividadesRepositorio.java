package mx.sicra.core.gastos;

import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/** Persistencia de las actividades distribuibles (cabecera + gasto + reparto). */
public interface ActividadesRepositorio {

    /** Las de la empresa en el periodo ({@code null} = sin límite), de la más reciente a la más antigua. */
    List<ActividadDistribuible> actividades(int idEmpresa, LocalDate desde, LocalDate hasta) throws SQLException;

    Optional<ActividadDistribuible> actividad(int id) throws SQLException;

    Optional<ConceptoGasto> concepto(int idActividad) throws SQLException;

    /** Da de alta con folio D-, renglones y reparto, todo o nada. Devuelve el id. */
    int crear(int idEmpresa, CabeceraGasto cabecera, GastoActividad gasto, List<FilaReparto> filas)
            throws SQLException;

    /** Cambia cabecera, renglones y reparto, todo o nada. */
    void actualizar(int id, CabeceraGasto cabecera, GastoActividad gasto, List<FilaReparto> filas) throws SQLException;

    /** Borra la actividad con sus renglones y su reparto, todo o nada. */
    void eliminar(int id) throws SQLException;

    List<LoteConGasto> lotesConGastos(int idEmpresa) throws SQLException;
}
