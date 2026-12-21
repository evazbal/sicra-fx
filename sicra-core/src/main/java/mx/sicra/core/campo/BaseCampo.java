package mx.sicra.core.campo;

/**
 * Plantas y superficie con que se reparte lo aplicado: en un lote, sus melgas reales ({@code v_lote_plantas}, la melga
 * «a distribuir» no suma); en una melga, las suyas.
 */
public record BaseCampo(double plantas, double superficie) {
}
