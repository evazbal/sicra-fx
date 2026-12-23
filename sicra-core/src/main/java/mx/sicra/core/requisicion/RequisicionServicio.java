package mx.sicra.core.requisicion;

import java.sql.SQLException;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import mx.sicra.core.servicio.ErrorNegocio;

/** Requisiciones de insumos: lista, alta, cambio, baja y el cálculo de compra. */
public class RequisicionServicio {

    public static final int MAX_DESCRIPCION = 250;

    private final RequisicionRepositorio repo;
    private final CalculoCompra calculo;

    public RequisicionServicio() {
        this(new RequisicionDAO(), new CalculoCompra());
    }

    public RequisicionServicio(RequisicionRepositorio repo, CalculoCompra calculo) {
        this.repo = repo;
        this.calculo = calculo;
    }

    public List<Requisicion> requisiciones(int idEmpresa) throws SQLException {
        return repo.requisiciones(idEmpresa);
    }

    public List<PedidoCompra> detalle(int id) throws SQLException {
        return repo.detalle(id);
    }

    public List<AplicacionCompra> aplicaciones(int idEmpresa) throws SQLException {
        return repo.aplicaciones(idEmpresa);
    }

    public ResultadoCompra calcular(List<PedidoCompra> pedidos, int idAlmacen, boolean ignorarInventario)
            throws SQLException {
        validarPedidos(pedidos);
        if (idAlmacen <= 0 && !ignorarInventario) {
            throw new ErrorNegocio("Elija el almacén cuya existencia se descuenta, o marque «Sin inventario».");
        }
        return calculo.calcular(pedidos, idAlmacen, ignorarInventario);
    }

    /** Al menos una aplicación, unidades &gt; 0 y sin repetir. */
    public static List<PedidoCompra> validarPedidos(List<PedidoCompra> pedidos) {
        if (pedidos.isEmpty()) {
            throw new ErrorNegocio("Marque las aplicaciones a comprar.");
        }
        Set<Integer> ids = new HashSet<>();
        for (PedidoCompra p : pedidos) {
            if (!(p.unidades() > 0)) {
                throw new ErrorNegocio("Las unidades de cada aplicación marcada deben ser mayores a cero.");
            }
            if (!ids.add(p.idAplicacion())) {
                throw new ErrorNegocio("Una aplicación está dos veces en la requisición.");
            }
        }
        return pedidos;
    }

    /** Descripción obligatoria, hasta 250 caracteres, en MAYÚSCULAS. */
    public static String validarDescripcion(String descripcion) {
        String d = descripcion == null ? "" : descripcion.strip().toUpperCase(Locale.ROOT);
        if (d.isEmpty()) {
            throw new ErrorNegocio("Capture la descripción de la requisición.");
        }
        if (d.length() > MAX_DESCRIPCION) {
            throw new ErrorNegocio("La descripción admite hasta " + MAX_DESCRIPCION + " caracteres.");
        }
        return d;
    }

    /** Alta ({@code id}=0) o cambio; devuelve la requisición guardada. */
    public Requisicion guardar(int idEmpresa, int id, String descripcion, List<PedidoCompra> pedidos)
            throws SQLException {
        String d = validarDescripcion(descripcion);
        validarPedidos(pedidos);
        Set<Integer> ids = new HashSet<>();
        pedidos.forEach(p -> ids.add(p.idAplicacion()));
        if (!repo.aplicacionesDeLaEmpresa(ids, idEmpresa).containsAll(ids)) {
            throw new ErrorNegocio("Una de las aplicaciones ya no existe o no es de un programa de la empresa.");
        }
        int folio = id;
        if (id > 0) {
            existente(id, idEmpresa);
            repo.actualizar(id, d, pedidos);
        } else {
            folio = repo.crear(idEmpresa, d, pedidos);
        }
        return existente(folio, idEmpresa);
    }

    public Requisicion darDeBaja(int id, int idEmpresa) throws SQLException {
        Requisicion r = existente(id, idEmpresa);
        repo.darDeBaja(id);
        return r;
    }

    private Requisicion existente(int id, int idEmpresa) throws SQLException {
        return repo.requisicion(id, idEmpresa)
                .orElseThrow(() -> new ErrorNegocio("La requisición " + id + " ya no existe o se dio de baja."));
    }
}
