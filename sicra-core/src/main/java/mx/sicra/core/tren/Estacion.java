package mx.sicra.core.tren;

import java.util.List;

/** Una estación (franja) del Tren: una etapa visible, con su título y color ({@code cat_etapa_cultivo.ColorHex}). */
public record Estacion(String clave, String titulo, String colorHex) {

    /** Respaldo si el catálogo no responde: las 8 estaciones de piña (colores de V228, dentro de la Paleta). */
    public static final List<Estacion> RESPALDO_PINA = List.of(
            new Estacion("ESTABLECIMIENTO", "Establecimiento", "#2D8E85"),
            new Estacion("VEGETATIVO_TEMPRANO", "Vegetativo Temprano", "#58955B"),
            new Estacion("PICO_VEGETATIVO", "Pico Vegetativo / Lista Inducción", "#D0882D"),
            new Estacion("EMERGENCIA", "Emergencia", "#2D7169"),
            new Estacion("FLORACION", "Floración / Antesis", "#476D8B"),
            new Estacion("DESARROLLO_FRUTO", "Desarrollo de Fruto", "#4C5BA6"),
            new Estacion("LLENADO", "Llenado", "#8C3A46"),
            new Estacion("PROXIMA_COSECHA", "Próxima a Cosecha", "#B6632D"));
}
