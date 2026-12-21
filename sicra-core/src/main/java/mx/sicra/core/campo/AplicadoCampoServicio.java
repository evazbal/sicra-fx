package mx.sicra.core.campo;

import java.sql.SQLException;
import java.util.List;
import mx.sicra.core.nutricion.CalculadoraAplicacion;

/**
 * Lo realmente aplicado en campo: acumulados por fecha del lote o de la melga, con la MISMA función que el programa
 * ({@link CalculadoraAplicacion#acumuladoPorFecha}); el último punto es el total del lote o de la melga. Fuente única
 * para las gráficas y reportes de campo construidos en Java.
 */
public class AplicadoCampoServicio {

    private final AplicadoCampoRepositorio repo;

    public AplicadoCampoServicio() {
        this(new AplicadoCampoDAO());
    }

    public AplicadoCampoServicio(AplicadoCampoRepositorio repo) {
        this.repo = repo;
    }

    public List<CalculadoraAplicacion.PuntoAcumulado> acumuladoLote(int idLote) throws SQLException {
        return CalculadoraAplicacion.acumuladoPorFecha(repo.aportesFechadosLote(idLote));
    }

    public List<CalculadoraAplicacion.PuntoAcumulado> acumuladoMelga(int idMelga) throws SQLException {
        return CalculadoraAplicacion.acumuladoPorFecha(repo.aportesFechadosMelga(idMelga));
    }

    public List<CalculadoraAplicacion.AporteFechado> aportesLote(int idLote) throws SQLException {
        return repo.aportesFechadosLote(idLote);
    }

    public List<CalculadoraAplicacion.AporteFechado> aportesMelga(int idMelga) throws SQLException {
        return repo.aportesFechadosMelga(idMelga);
    }

    /** Cantidad de producto acumulada por fecha (insumos que aportan nutrientes), a 6 decimales. */
    public List<DosisFechada> insumosAcumuladosLote(int idLote) throws SQLException {
        List<DosisFechada> l = new java.util.ArrayList<>();
        double acum = 0;
        for (DosisFechada d : repo.dosisPorFechaLote(idLote)) {
            acum = CalculadoraAplicacion.redondear6(acum + d.cantidad());
            l.add(new DosisFechada(d.fecha(), acum));
        }
        return l;
    }

    public BaseCampo baseLote(int idLote) throws SQLException {
        return repo.baseLote(idLote);
    }

    public BaseCampo baseMelga(int idMelga) throws SQLException {
        return repo.baseMelga(idMelga);
    }
}
