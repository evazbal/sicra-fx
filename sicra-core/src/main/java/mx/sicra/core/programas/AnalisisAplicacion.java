package mx.sicra.core.programas;

import mx.sicra.core.nutricion.AnalisisSolucion;
import mx.sicra.core.nutricion.Semaforo;
import mx.sicra.core.nutricion.TotalesAplicacion;

/** Todo lo calculado de una aplicación: totales, semáforo (si hay zona) y la calculadora de la solución. */
public record AnalisisAplicacion(TotalesAplicacion totales, Semaforo semaforo, AnalisisSolucion solucion) {
}
