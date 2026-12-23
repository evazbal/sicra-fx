package mx.sicra.core.eventos;

/**
 * Una melga elegida en Aplicación Múltiple y qué parte de ella se trabajó.
 *
 * @param porcentaje parte de la melga que se trabajó, 1 a 100 (sus plantas cuentan en esa proporción)
 */
public record DestinoMultiple(int idMelga, int porcentaje) {

    public static DestinoMultiple completa(int idMelga) {
        return new DestinoMultiple(idMelga, 100);
    }
}
