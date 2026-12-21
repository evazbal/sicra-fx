package mx.sicra.core.programas;

import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import mx.sicra.core.nutricion.CalculadoraAplicacion;

/** Lectura de los programas de nutrición ({@code prognut}, {@code aplicaciones}, {@code aplicaciones_detalles}). */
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
}
