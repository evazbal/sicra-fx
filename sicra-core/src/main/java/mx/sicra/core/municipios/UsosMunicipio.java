package mx.sicra.core.municipios;

import java.util.ArrayList;
import java.util.List;

/** Quién usa un municipio (todas son llaves foráneas por id: renombrarlo no afecta a nadie). */
public record UsosMunicipio(int predios, int personal, int contratos, int estaciones) {

    public static final UsosMunicipio NINGUNO = new UsosMunicipio(0, 0, 0, 0);

    public boolean enUso() {
        return predios + personal + contratos + estaciones > 0;
    }

    /** Ej. "19 predios, 32 empleados y 1 estación climática". Vacío si no está en uso. */
    public String descripcion() {
        List<String> partes = new ArrayList<>();
        agregar(partes, predios, "predio", "predios");
        agregar(partes, personal, "empleado", "empleados");
        agregar(partes, contratos, "contrato de renta", "contratos de renta");
        agregar(partes, estaciones, "estación climática", "estaciones climáticas");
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
