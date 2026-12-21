package mx.sicra.core.programas;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import mx.sicra.core.nutricion.AnalisisSolucion;
import mx.sicra.core.nutricion.CalculadoraAplicacion;
import mx.sicra.core.nutricion.InsumoAplicado;
import mx.sicra.core.nutricion.QuimicaSolucion;
import mx.sicra.core.nutricion.RangosBalance;
import mx.sicra.core.nutricion.Semaforo;
import mx.sicra.core.nutricion.TotalesAplicacion;
import mx.sicra.core.nutricion.TotalesPrograma;

/** Programas de nutrición: lectura y cálculo de aplicaciones y programas (las reglas, en {@code nutricion}). */
public class ProgramasServicio {

    private final ProgramasRepositorio repo;

    public ProgramasServicio() {
        this(new ProgramasDAO());
    }

    public ProgramasServicio(ProgramasRepositorio repo) {
        this.repo = repo;
    }

    public List<ProgramaListado> programas(int idEmpresa) throws SQLException {
        return repo.programas(idEmpresa);
    }

    public List<ZonaProduccion> zonas(int idCultivo) throws SQLException {
        return repo.zonas(idCultivo);
    }

    public List<AplicacionListado> aplicaciones(int idPrograma) throws SQLException {
        return repo.aplicaciones(idPrograma);
    }

    public Optional<EncabezadoAplicacion> encabezado(int idAplicacion) throws SQLException {
        return repo.encabezado(idAplicacion);
    }

    public LinkedHashMap<String, String> etapasObjetivo(int idCultivo) throws SQLException {
        return repo.etapasObjetivo(idCultivo);
    }

    /** El diseño de la aplicación con el último precio de cada insumo como costo (0 si no tiene precio). */
    public List<RenglonDiseno> diseno(int idAplicacion) throws SQLException {
        Map<Integer, Float> precios = repo.ultimosPrecios();
        List<RenglonDiseno> l = new ArrayList<>();
        for (RenglonDiseno r : repo.diseno(idAplicacion)) {
            l.add(r.conCosto(precios.getOrDefault(r.idInsumo(), 0f)));
        }
        return l;
    }

    /** Insumos para añadir al diseño (dosis 0, con su último precio), en el orden pedido; omite los que no existen. */
    public List<RenglonDiseno> paraAnadir(List<Integer> idsInsumo) throws SQLException {
        Map<Integer, Float> precios = repo.ultimosPrecios();
        List<RenglonDiseno> l = new ArrayList<>();
        for (int id : idsInsumo) {
            repo.insumoParaDiseno(id).ifPresent(r -> l.add(r.conCosto(precios.getOrDefault(id, 0f))));
        }
        return l;
    }

    /**
     * Totales, semáforo y calculadora de un diseño.
     *
     * @param zona banda de la zona de producción; {@code null} = sin semáforo
     */
    public static AnalisisAplicacion analizar(List<RenglonDiseno> diseno, int volAgua, RangosBalance zona) {
        List<InsumoAplicado> aplicados = new ArrayList<>();
        List<QuimicaSolucion.Componente> mezcla = new ArrayList<>();
        for (RenglonDiseno r : diseno) {
            aplicados.add(r.aplicado());
            if (r.esNutriente()) {
                mezcla.add(r.componente());
            }
        }
        TotalesAplicacion t = CalculadoraAplicacion.totales(aplicados, volAgua);
        Semaforo s = zona == null ? null : CalculadoraAplicacion.semaforoAplicacion(t, zona);
        return new AnalisisAplicacion(t, s, AnalisisSolucion.de(mezcla, volAgua));
    }

    /** Aporte acumulado y costo de todas las aplicaciones del programa. */
    public TotalesPrograma totalesPrograma(int idPrograma) throws SQLException {
        return CalculadoraAplicacion.totalesPrograma(repo.aportesPrograma(idPrograma));
    }

    /** Acumulado del programa fecha por fecha (gráficas de acumulados por hectárea y por planta). */
    public java.util.List<CalculadoraAplicacion.PuntoAcumulado> acumuladoPorFecha(int idPrograma) throws SQLException {
        return CalculadoraAplicacion.acumuladoPorFecha(repo.aportesFechadosPrograma(idPrograma));
    }
}
