package mx.sicra.core.maquinaria;

/**
 * Resultado de revisar una lectura contra la serie del equipo.
 *
 * @param error     impide guardarla; vacío si es válida
 * @param aviso     se guarda, pero conviene revisarla (p. ej. kilómetros por día muy altos o ya hay lectura ese día)
 * @param uso       uso del periodo desde la lectura anterior; {@code null} si no hay anterior
 * @param porDia    uso promedio por día desde la anterior; {@code null} si no hay anterior
 * @param reemplaza la lectura que ya existe ese día y que se corregiría; {@code null} si no hay
 */
public record RevisionLectura(String error, String aviso, Double uso, Double porDia, Lectura reemplaza) {

    public boolean valida() {
        return error.isEmpty();
    }

    static RevisionLectura falla(String error) {
        return new RevisionLectura(error, "", null, null, null);
    }
}
