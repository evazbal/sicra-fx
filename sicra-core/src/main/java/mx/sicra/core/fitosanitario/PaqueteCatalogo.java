package mx.sicra.core.fitosanitario;

import java.util.ArrayList;
import java.util.List;

/**
 * Formato JSON del catálogo fitosanitario publicado. NO cambiar los nombres de los campos: los leen los equipos con
 * versiones anteriores de SiCRA (campos públicos, sin getters, como lo serializa Jackson hoy).
 */
public final class PaqueteCatalogo {

    private PaqueteCatalogo() {
    }

    /** Lo que se publica: el paquete (Base64) y su firma. */
    public static class SobreFirmado {
        public int version;
        public String generado;
        public String payloadB64;
        public String firmaB64;
    }

    public static class BundleCatalogo {
        public int version;
        public String generado;
        public List<AgenteBundle> agentes = new ArrayList<>();
        public List<RelacionBundle> relaciones = new ArrayList<>();
    }

    public static class AgenteBundle {
        public String claveCatalogo, nombreComun, nombreCientifico, autor, tipoAgente, subtipo, ordenTax, familiaTax,
                agenteCausal, morfologia, biologiaCiclo;
        public boolean esVector;
        /** DEPRECADO: la ficha de piña, para equipos con 6.24.0. */
        public FichaBundle ficha;
        /** Multicultivo: una por cultivo. */
        public List<FichaBundle> fichas = new ArrayList<>();
        public List<FotoBundle> fotos = new ArrayList<>();
    }

    public static class FichaBundle {
        /** Clave estable del cultivo (en el equipo que la recibe se busca por nombre). */
        public String cultivoNombre;
        public String estatusZona, danoSintomas, condicionesFavorables, monitoreoMetodo, unidadMonitoreo,
                potencialDano, potencialDanoNota, manejoCultural, manejoBiologico, manejoEtologicoFisico,
                manejoGenetico, manejoResistencia, relacionNutricional, referencias, notasLocales;
        public List<UmbralBundle> umbrales = new ArrayList<>();
        public List<ControlBundle> controles = new ArrayList<>();
        public List<PredispBundle> predisposiciones = new ArrayList<>();
    }

    public static class UmbralBundle {
        public Integer idEtapa;
        public String umbralTexto;
        public Double umbralValor;
        public String umbralOperador, notas;
    }

    public static class ControlBundle {
        public String ingredienteActivo, sistemaGrupo, codigoGrupo, dosis, momento, notas;
        public Integer phiDias, reentradaHoras;
    }

    public static class PredispBundle {
        public String factor, nivel, notas;
    }

    public static class FotoBundle {
        public String claveFoto, etiqueta, imagenB64;
        public Integer orden;
    }

    public static class RelacionBundle {
        public String claveOrigen, claveRel, tipoRelacion, notas;
    }
}
