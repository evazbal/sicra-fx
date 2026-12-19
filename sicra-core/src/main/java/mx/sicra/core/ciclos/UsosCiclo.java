package mx.sicra.core.ciclos;

import java.util.ArrayList;
import java.util.List;

/**
 * Registros que usan un ciclo. Lotes, salidas y sobrantes lo protegen con llave foránea; los programas
 * nutricionales ({@code prognut.Ciclo}, por NOMBRE) y los análisis de BioBalance ({@code id_ciclo}) no
 * tienen llave: sin este conteo, borrar el ciclo los dejaría huérfanos.
 */
public record UsosCiclo(int lotes, int salidas, int sobrantes, int programas, int analisis) {

    public int total() {
        return lotes + salidas + sobrantes + programas + analisis;
    }

    public boolean enUso() {
        return total() > 0;
    }

    /** Ej. "12 lotes, 1 salida de almacén y 3 análisis". Vacío si no está en uso. */
    public String descripcion() {
        List<String> partes = new ArrayList<>();
        agregar(partes, lotes, "lote", "lotes");
        agregar(partes, salidas, "salida de almacén", "salidas de almacén");
        agregar(partes, sobrantes, "sobrante de campo", "sobrantes de campo");
        agregar(partes, programas, "programa nutricional", "programas nutricionales");
        agregar(partes, analisis, "análisis", "análisis");
        if (partes.size() <= 1) {
            return String.join("", partes);
        }
        return String.join(", ", partes.subList(0, partes.size() - 1)) + " y " + partes.get(partes.size() - 1);
    }

    private static void agregar(List<String> partes, int n, String singular, String plural) {
        if (n > 0) {
            partes.add(n + " " + (n == 1 ? singular : plural));
        }
    }
}
