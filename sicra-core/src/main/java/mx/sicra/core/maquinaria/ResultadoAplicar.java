package mx.sicra.core.maquinaria;

/**
 * Resultado de aplicar un perfil a un equipo.
 *
 * @param omitidos     el equipo ya tenía un plan para ese servicio (se respeta el suyo)
 * @param noAplicables solo vencían por uso y el equipo no tiene medidor
 * @param usoIgnorado  se crearon solo con su criterio de calendario (equipo sin medidor)
 * @param planes       ids de los planes creados (auditoría)
 */
public record ResultadoAplicar(int creados, int omitidos, int noAplicables, int usoIgnorado,
        java.util.List<Integer> planes) {

    public String resumen() {
        StringBuilder sb = new StringBuilder("Planes creados: ").append(creados);
        if (omitidos > 0) {
            sb.append("\nOmitidos (el equipo ya tenía ese servicio): ").append(omitidos);
        }
        if (noAplicables > 0) {
            sb.append("\nNo aplicables (solo vencen por uso y el equipo no tiene medidor): ").append(noAplicables);
        }
        if (usoIgnorado > 0) {
            sb.append("\nCreados solo con calendario (el equipo no tiene medidor): ").append(usoIgnorado);
        }
        return sb.toString();
    }
}
