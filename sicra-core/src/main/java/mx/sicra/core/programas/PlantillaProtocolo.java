package mx.sicra.core.programas;

/** Plantilla de protocolo ({@code cat_protocolos_nutricion}) de la que se puede generar un programa. */
public record PlantillaProtocolo(int id, String nombre) {

    @Override
    public String toString() {
        return nombre;
    }
}
