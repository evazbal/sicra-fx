package mx.sicra.core.maquinaria;

import java.time.LocalDate;

/**
 * Resultado de evaluar un plan.
 *
 * @param detalle       «Vencido hace 3 días · Faltan 40 h»
 * @param diasRestantes {@code null} si el plan no es por calendario o no tiene referencia
 * @param usoRestante   {@code null} si el plan no es por uso o falta lectura
 * @param proximaFecha  cuándo vence por calendario
 * @param proximaLectura en qué lectura vence por uso
 */
public record EstadoPlan(Semaforo semaforo, String detalle, Integer diasRestantes, Double usoRestante,
        LocalDate proximaFecha, Double proximaLectura) {
}
