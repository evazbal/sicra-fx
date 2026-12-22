package mx.sicra.core.gastos;

import java.util.List;

/** Resultado de repartir el gasto de una actividad entre los lotes. */
public record Reparto(List<FilaReparto> filas, List<AvisoReparto> avisos) {

    public Reparto {
        filas = List.copyOf(filas);
        avisos = List.copyOf(avisos);
    }

    /** Suma de lo asignado a un tipo de gasto (para cuadrar contra el total capturado). */
    public double importe(TipoGasto tipo) {
        return filas.stream().filter(f -> f.tipo() == tipo).mapToDouble(FilaReparto::importe).sum();
    }
}
