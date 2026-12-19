package mx.sicra.core.cultivos;

/**
 * Un cultivo del catálogo ({@code cat_cultivo}). SiCRA es multicultivo: ninguna pantalla debe asumir piña;
 * se trabaja siempre con el {@code idCultivo}.
 *
 * @param requiereTipoPlanta el cultivo se siembra con material clasificado por tipo de planta (p. ej. hijuelos
 *                           de piña)
 */
public record Cultivo(int id, String nombre, boolean requiereTipoPlanta) {

    @Override
    public String toString() {
        return nombre;
    }
}
