package mx.sicra.core.protocolos;

import mx.sicra.core.nutricion.Semaforo;

/**
 * Balance nutrimental del protocolo ya calculado: relación nutriente/K contra la zona elegida, del evento a la vista
 * y del protocolo completo. El cálculo vive en SiCRA ({@code Procesos.Protocolo.CalculoBalanceProtocolo}, el mismo
 * del reporte, sobre {@code mx.sicra.core.nutricion.CalculadoraAplicacion}); esto lo lleva a la pantalla JavaFX.
 *
 * @param zona        nombre de la zona usada; vacío = sin zona (no hay semáforo)
 * @param evento      semáforo del evento; null si no hay evento elegido o no hay zona
 * @param protocolo   semáforo del protocolo completo; null si no hay zona
 * @param etapaEvento etapa fenológica del evento por su DDS; vacío si no se pudo ubicar
 * @param colorEtapa  color de la etapa en el catálogo ({@code #RRGGBB}); vacío si no hay
 */
public record BalanceNutrimental(String zona, Semaforo evento, Semaforo protocolo, String etapaEvento,
        String colorEtapa) {

    public static final BalanceNutrimental VACIO = new BalanceNutrimental("", null, null, "", "");
}
