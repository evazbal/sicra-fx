package mx.sicra.core.maquinaria;

import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import mx.sicra.core.gastos.FilaReparto;
import mx.sicra.core.gastos.GastoActividad;

/** Persistencia de las órdenes de servicio (actividad distribuible + servicios + gasto, siempre juntos). */
public interface OrdenesRepositorio {

    /** Órdenes del equipo, las más recientes primero. */
    List<OrdenServicio> ordenes(int idMaquinaria) throws SQLException;

    Optional<OrdenServicio> orden(int id) throws SQLException;

    /** Órdenes de la empresa con fecha en el periodo (ambos días incluidos), por fecha y folio. */
    List<OrdenServicio> ordenesDeEmpresa(int idEmpresa, java.time.LocalDate inicio, java.time.LocalDate fin)
            throws SQLException;

    List<LineaOrden> lineas(int idOrden) throws SQLException;

    GastoActividad gasto(int idOrden) throws SQLException;

    Optional<ActividadCosto> actividadCosto(int idEmpresa) throws SQLException;

    void guardarActividadCosto(int idEmpresa, int idActividades) throws SQLException;

    /** Crea la actividad (con folio), sus servicios, su gasto y su reparto, todo o nada; devuelve el id. */
    int crear(int idEmpresa, int idActividades, int idMaquinaria, DatosOrden d, GastoActividad g,
            List<FilaReparto> filas) throws SQLException;

    /** Actualiza cabecera, servicios (altas y bajas), gasto y reparto, todo o nada. */
    void actualizar(int idOrden, int idMaquinaria, DatosOrden d, GastoActividad g, List<FilaReparto> filas)
            throws SQLException;

    /** Borra la orden completa: servicios, gasto, reparto y la actividad. */
    void eliminar(int idOrden) throws SQLException;
}
