package mx.sicra.core.programas;

import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import mx.sicra.core.nutricion.CalculadoraAplicacion;

/**
 * Lectura y escritura de los programas de nutrición ({@code prognut}, {@code aplicaciones},
 * {@code aplicaciones_detalles}). Las reglas están en {@link ProgramasServicio}.
 */
public interface ProgramasRepositorio {

    /** Programas de la empresa, por cultivo, nombre y ciclo. */
    List<ProgramaListado> programas(int idEmpresa) throws SQLException;

    /** Zonas de producción del cultivo, por región. */
    List<ZonaProduccion> zonas(int idCultivo) throws SQLException;

    /** Aplicaciones del programa, por fecha. */
    List<AplicacionListado> aplicaciones(int idPrograma) throws SQLException;

    Optional<EncabezadoAplicacion> encabezado(int idAplicacion) throws SQLException;

    /** Insumos de la aplicación con su dosis y composición (costo en 0: lo pone el servicio), por orden de mezcla. */
    List<RenglonDiseno> diseno(int idAplicacion) throws SQLException;

    /** Un insumo listo para añadirse al diseño (dosis 0, costo 0), o vacío si no existe. */
    Optional<RenglonDiseno> insumoParaDiseno(int idInsumo) throws SQLException;

    /** Último precio de cada insumo (idInsumo → precio). */
    Map<Integer, Float> ultimosPrecios() throws SQLException;

    /** Lo que aporta cada insumo de cada aplicación del programa (con su último precio), para los totales. */
    List<CalculadoraAplicacion.AporteRenglon> aportesPrograma(int idPrograma) throws SQLException;

    /** Igual que {@link #aportesPrograma} con la fecha de cada aplicación, ordenados por fecha (acumulados). */
    List<CalculadoraAplicacion.AporteFechado> aportesFechadosPrograma(int idPrograma) throws SQLException;

    /** Etapas fenológicas del cultivo (clave → título), en orden. */
    LinkedHashMap<String, String> etapasObjetivo(int idCultivo) throws SQLException;

    // ------------------------------------------------------------------ escritura del programa

    /** Da de alta el programa (sin aplicaciones); devuelve su id. */
    int crear(int idEmpresa, DatosPrograma d) throws SQLException;

    /**
     * Guarda los datos del programa en una transacción; con {@code propagarZona} también pone la zona en TODAS sus
     * aplicaciones (sus semáforos se calculan con ella) y con {@code propagarDensidad} su densidad de siembra (sus
     * aportes por planta se calculan con ella). Devuelve cuántas aplicaciones se actualizaron.
     */
    int actualizar(int idPrograma, DatosPrograma d, boolean propagarZona, boolean propagarDensidad)
            throws SQLException;

    /**
     * Copia el programa con sus aplicaciones y los insumos de cada una (nombre «Clon_…»); devuelve el id del clon.
     * No copia lo de campo (lotes, destino por melgas, actividades).
     */
    int clonar(int idPrograma) throws SQLException;

    UsosPrograma usos(int idPrograma) throws SQLException;

    /** Borra el programa, sus aplicaciones y sus insumos en una transacción (quien llama ya revisó los usos). */
    void eliminar(int idPrograma) throws SQLException;

    /** Plantillas de protocolo del cultivo, por nombre. */
    List<PlantillaProtocolo> plantillas(int idCultivo) throws SQLException;
}
