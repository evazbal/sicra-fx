package mx.sicra.core.programas;

/**
 * Dónde se usa un programa o sus aplicaciones: lo que impide eliminarlo.
 *
 * @param lotes           lotes que siguen el programa
 * @param actividades     actividades de campo que registraron alguna de sus aplicaciones
 * @param requisiciones   renglones de requisición de compra de sus aplicaciones
 * @param ordenesTecnicas órdenes técnicas de sus aplicaciones
 * @param reportesMovil   reportes desde campo (SiCRA Móvil) de sus aplicaciones
 * @param aplicaciones    aplicaciones del programa (se eliminan con él)
 */
public record UsosPrograma(int lotes, int actividades, int requisiciones, int ordenesTecnicas, int reportesMovil,
        int aplicaciones) {

    /** ¿Algo impide eliminarlo? */
    public boolean enUso() {
        return lotes + actividades + requisiciones + ordenesTecnicas + reportesMovil > 0;
    }
}
