package mx.sicra.core.eventos;

/** Un predio de la empresa (primer combo de Eventos). */
public record PredioCampo(int id, String nombre) {

    @Override
    public String toString() {
        return nombre;
    }
}
