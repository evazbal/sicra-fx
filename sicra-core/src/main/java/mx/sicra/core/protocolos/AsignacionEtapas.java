package mx.sicra.core.protocolos;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * «Asignar etapas»: la etapa fenológica que el catálogo del cultivo da a cada evento por su DDS (con la inducción
 * marcada). La calcula SiCRA (motor de etapas del protocolo); la pantalla la confirma y la guarda con
 * {@link ProtocolosServicio#cambiarFases}.
 *
 * @param hayEtapas     el cultivo tiene etapas en el catálogo
 * @param induccionDds  DDS del evento de inducción; null = sin inducción (solo etapas pre-inducción)
 * @param fasePorEvento id del evento → título de su etapa ("" si su DDS no cae en ninguna)
 */
public record AsignacionEtapas(boolean hayEtapas, Integer induccionDds, Map<Integer, String> fasePorEvento) {

    public AsignacionEtapas {
        fasePorEvento = Collections.unmodifiableMap(new LinkedHashMap<>(fasePorEvento));
    }

    public static final AsignacionEtapas SIN_ETAPAS = new AsignacionEtapas(false, null, Map.of());
}
