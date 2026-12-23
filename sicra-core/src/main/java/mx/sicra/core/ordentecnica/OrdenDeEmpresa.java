package mx.sicra.core.ordentecnica;

/** Una orden técnica con el nombre de su lote (lista de todas las órdenes de la empresa, en Informes). */
public record OrdenDeEmpresa(OrdenTecnica orden, String lote) {

    public OrdenDeEmpresa {
        lote = lote == null ? "" : lote;
    }
}
