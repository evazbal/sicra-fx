package mx.sicra.fx.mapalotes;

/** Opción de los filtros del mapa (cultivo o predio); id 0 = todos. */
public record FiltroMapa(int id, String nombre) {

    @Override
    public String toString() {
        return nombre;
    }
}
