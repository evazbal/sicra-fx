package mx.sicra.core.lotes;

/** Opción de un combo (estación climática, plantilla de protocolo, lote de origen). {@code id} null = «ninguna». */
public record Opcion(Integer id, String nombre) {

    @Override
    public String toString() {
        return nombre;
    }
}
