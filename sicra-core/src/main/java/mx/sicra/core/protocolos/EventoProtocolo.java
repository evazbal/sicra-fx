package mx.sicra.core.protocolos;

/** Un evento (aplicación) de la plantilla ({@code det_protocolo_aplicaciones}). {@code id} 0 = aún sin guardar. */
public record EventoProtocolo(int id, int idProtocolo, int dds, String fase, String descripcion, int aguaHa,
        boolean induccion, int insumos) {

    public EventoProtocolo {
        fase = fase == null ? "" : fase;
        descripcion = descripcion == null ? "" : descripcion;
    }
}
