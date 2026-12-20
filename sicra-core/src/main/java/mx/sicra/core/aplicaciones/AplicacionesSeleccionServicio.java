package mx.sicra.core.aplicaciones;

import java.sql.SQLException;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;

/** Selector de aplicación del programa: qué se ofrece, cuál se sugiere y el detalle de insumos. */
public class AplicacionesSeleccionServicio {

    private final AplicacionesSeleccionRepositorio repo;

    public AplicacionesSeleccionServicio() {
        this(new AplicacionesSeleccionDAO());
    }

    public AplicacionesSeleccionServicio(AplicacionesSeleccionRepositorio repo) {
        this.repo = repo;
    }

    /** @param hoy fecha de referencia para sugerir la aplicación más cercana */
    public ConsultaAplicaciones consultar(PedidoAplicacion pedido, LocalDate hoy) throws SQLException {
        List<AplicacionElegible> l = repo.listar(pedido.idPrograma());
        ConsultaAplicaciones q = new ConsultaAplicaciones(pedido, l, 0);
        int sugerida = l.stream().filter(q::elegible).filter(a -> a.fecha() != null)
                // la más cercana; a igual distancia, la que viene (no la pasada)
                .min(Comparator.comparingLong((AplicacionElegible a) -> Math.abs(ChronoUnit.DAYS.between(hoy, a.fecha())))
                        .thenComparing(a -> a.fecha().isBefore(hoy)))
                .map(AplicacionElegible::id).orElse(0);
        return new ConsultaAplicaciones(pedido, l, sugerida);
    }

    public List<InsumoDeAplicacion> insumos(int idAplicacion) throws SQLException {
        return repo.insumos(idAplicacion);
    }
}
