package mx.sicra.core.lotes;

/**
 * Configuración del sistema de cultivo del lote (tabla 1:1 {@code lote_sistema_cultivo}). Sí/No: null = no
 * especificado, 1 = Sí, 0 = No; distancias en cm (null = vacío).
 */
public record SistemaCultivo(String sistemaRiego, Integer fertirriego, Integer encamado, Integer hilerasPorCama,
        Integer anchoCamaCm, Integer distEntreCamasCm, Integer distEntreHilerasCm, Integer distEntrePlantasCm,
        String sistemaSiembra, String orientacion, Integer acolchadoPlastico, String colorAcolchado,
        Integer coberturaPlastica, Integer mallasombra) {

    public static final java.util.List<String> SISTEMAS_RIEGO =
            java.util.List.of("TEMPORAL", "GOTEO", "ASPERSION", "MICROASPERSION", "GRAVEDAD");
    public static final java.util.List<String> SISTEMAS_SIEMBRA = java.util.List.of("RECTANGULAR", "TRESBOLILLO");
    public static final java.util.List<String> COLORES_ACOLCHADO =
            java.util.List.of("PLATA", "NEGRO", "BLANCO", "TRANSPARENTE", "OTRO");

    public static SistemaCultivo vacio() {
        return new SistemaCultivo(null, null, null, null, null, null, null, null, null, null, null, null, null, null);
    }
}
