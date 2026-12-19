package mx.sicra.core.servicio;

/**
 * Una regla del negocio impidió la operación (dato inválido, duplicado, registro en uso…). El mensaje
 * está escrito PARA EL USUARIO: la pantalla lo muestra tal cual como aviso, no como error técnico.
 * Los fallos técnicos (base de datos caída, SQL) siguen siendo {@link java.sql.SQLException}.
 */
public class ErrorNegocio extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public ErrorNegocio(String mensajeParaElUsuario) {
        super(mensajeParaElUsuario);
    }
}
