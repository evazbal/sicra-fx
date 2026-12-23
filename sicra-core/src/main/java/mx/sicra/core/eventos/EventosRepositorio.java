package mx.sicra.core.eventos;

import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import mx.sicra.core.gastos.ConceptoGasto;

/** Acceso a las actividades de melga (actividadmelgas + mano de obra, insumos y aplicaciones). */
public interface EventosRepositorio {

    List<ActividadMelga> actividades(int idMelga) throws SQLException;

    Optional<ActividadMelga> actividad(int id) throws SQLException;

    CapturaActividad captura(int id) throws SQLException;

    /** Concepto del catálogo: activo = actividad y categoría activas. */
    Optional<ConceptoGasto> concepto(int idActividad) throws SQLException;

    /** Insumos de una aplicación del programa con su ÚLTIMO precio, listos para agregarse con esas unidades. */
    List<RenglonInsumoCampo> insumosDeAplicacion(int idAplicacion, double unidades) throws SQLException;

    /** Mayor boleta registrada + 1 (secuencia única con Aplicación Múltiple y el móvil). */
    int siguienteBoleta() throws SQLException;

    /**
     * Alta en una transacción. Si {@code boletaSugerida} ya la tomó otro usuario mientras se capturaba, usa la
     * siguiente; devuelve [id, boleta usada].
     */
    int[] crear(int idMelga, CabeceraActividad cabecera, CapturaActividad captura, boolean boletaSugerida)
            throws SQLException;

    /**
     * Alta de la MISMA actividad en varias melgas (Aplicación Múltiple), cada una con su captura, todo en UNA
     * transacción y con la misma boleta (si {@code boletaSugerida} ya la tomó otro, la siguiente).
     */
    Altas crearVarias(List<Integer> idMelgas, CabeceraActividad cabecera, List<CapturaActividad> capturas,
            boolean boletaSugerida) throws SQLException;

    /** Ids creados (en el orden de las melgas) y la boleta usada. */
    record Altas(List<Integer> ids, int boleta) {
        public Altas {
            ids = List.copyOf(ids);
        }
    }

    /** Cambia cabecera y renglones (altas, cambios y bajas por id) en una transacción. */
    void actualizar(int id, CabeceraActividad cabecera, CapturaActividad captura) throws SQLException;

    void eliminar(int id) throws SQLException;

    int eliminarPorBoleta(int boleta) throws SQLException;

    int mover(List<Integer> ids, int idMelga) throws SQLException;
}
