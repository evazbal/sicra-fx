package mx.sicra.core.fitosanitario;

/**
 * Control químico de una ficha: ingrediente activo con su grupo de modo de acción (IRAC/FRAC/HRAC), dosis, momento,
 * intervalo de seguridad (PHI, días) y reentrada (horas). Fila de {@code fito_ficha_control}; el orden es el de la
 * lista.
 */
public record Control(String ingrediente, String sistema, String codigo, String dosis, String momento,
        Integer idEtapa, Integer phiDias, Integer reentradaHoras, String notas) {

    public Control {
        ingrediente = Textos.limpio(ingrediente);
        sistema = Textos.limpio(sistema);
        codigo = Textos.limpio(codigo);
        dosis = Textos.limpio(dosis);
        momento = Textos.limpio(momento);
        notas = Textos.limpio(notas);
    }

    /** Sin ingrediente activo: el renglón no cuenta. */
    public boolean vacio() {
        return ingrediente.isEmpty();
    }

    /** «IRAC 4A», para mostrar. */
    public String grupo() {
        return (sistema + " " + codigo).strip();
    }
}
