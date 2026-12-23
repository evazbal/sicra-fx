package mx.sicra.fx.programas;

import java.awt.Window;
import java.util.List;
import mx.sicra.core.requisicion.PedidoCompra;

/**
 * Lo que Pineapple da a Requisiciones: auditoría, impresión (Jasper) y «Ver aplicación». Los callbacks con ventana se
 * llaman en el hilo de Swing.
 *
 * @param auditar tras guardar o dar de baja (tabla, operación, id), en un hilo de trabajo; puede ser {@code null}
 */
public record OpcionesRequisiciones(int idEmpresa, String razonSocial, int idUsuario, Auditoria auditar,
        Impresion impresion, VerAplicacion verAplicacion) {

    public interface Auditoria {
        void registrar(String tabla, String operacion, Object id);
    }

    /** Lo que se imprime: la requisición guardada con el almacén y la opción de inventario elegidos. */
    public record Pedido(int folio, List<PedidoCompra> pedidos, int idAlmacen, String almacen,
            boolean ignorarInventario, boolean detalle) {
        public Pedido {
            pedidos = List.copyOf(pedidos);
        }
    }

    public interface Impresion {
        void imprimir(Window duenio, Pedido pedido);
    }

    public interface VerAplicacion {
        void ver(Window duenio, int idAplicacion, String programa);
    }

    public static OpcionesRequisiciones minimas(int idEmpresa) {
        return new OpcionesRequisiciones(idEmpresa, "", 0, null, null, null);
    }
}
