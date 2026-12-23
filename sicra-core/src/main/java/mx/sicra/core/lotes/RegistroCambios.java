package mx.sicra.core.lotes;

/** Deja constancia de un alta, cambio o baja (bitácora de auditoría de la aplicación). */
@FunctionalInterface
public interface RegistroCambios {

    void registrar(String tabla, String operacion, Object id);

    RegistroCambios NINGUNO = (t, o, i) -> { };
}
