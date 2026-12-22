package mx.sicra.core.maquinaria;


/** Plan preventivo de un servicio para un equipo ({@code maquinaria_plan_mtto}; uno por equipo y servicio). */
public record PlanMtto(int id, int idMaquinaria, DatosPlan datos, String servicio, boolean servicioActivo,
        int mantenimientos) {

    public CriterioMtto criterio() {
        return datos.criterio();
    }
}
