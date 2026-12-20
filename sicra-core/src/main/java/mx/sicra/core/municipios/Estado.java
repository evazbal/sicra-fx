package mx.sicra.core.municipios;

/**
 * Un estado de la República ({@code cat_estado}).
 *
 * @param id          clave INEGI (1 Aguascalientes … 30 Veracruz … 32 Zacatecas)
 * @param abreviatura p. ej. "Ver.", "Q. Roo", "CDMX"
 */
public record Estado(int id, String nombre, String abreviatura) {

    @Override
    public String toString() {
        return nombre;
    }
}
