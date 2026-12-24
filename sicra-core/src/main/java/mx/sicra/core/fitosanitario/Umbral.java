package mx.sicra.core.fitosanitario;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Umbral de ACCIÓN de una ficha, general ({@code idEtapa} null) o por etapa. Fila de {@code fito_ficha_umbral}.
 * El valor se guarda a 3 decimales (decimal(10,3)); aquí ya llega redondeado, así lo capturado y lo leído se comparan
 * iguales.
 */
public record Umbral(Integer idEtapa, String etapa, String operador, Double valor, String texto, String notas) {

    public Umbral {
        idEtapa = idEtapa != null && idEtapa <= 0 ? null : idEtapa;
        etapa = Textos.limpio(etapa);
        operador = Textos.limpio(operador);
        valor = valor == null ? null : BigDecimal.valueOf(valor).setScale(3, RoundingMode.HALF_UP).doubleValue();
        texto = Textos.limpio(texto);
        notas = Textos.limpio(notas);
    }

    /** Sin etapa, sin valor y sin texto: el renglón no cuenta. */
    public boolean vacio() {
        return idEtapa == null && valor == null && texto.isEmpty();
    }

    /** Igual en lo que se guarda (el nombre de la etapa es de lectura). */
    public boolean mismo(Umbral o) {
        return o != null && java.util.Objects.equals(idEtapa, o.idEtapa) && operador.equals(o.operador)
                && java.util.Objects.equals(valor, o.valor) && texto.equals(o.texto) && notas.equals(o.notas);
    }
}
