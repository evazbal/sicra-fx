package mx.sicra.core.insumos.catalogo;

/** Un insumo NUTRIENTE activo al que le faltan datos fisicoquímicos (para la IA): «CE, pH, forma de N». */
public record InsumoIncompleto(int id, String nombre, String faltantes) {
}
