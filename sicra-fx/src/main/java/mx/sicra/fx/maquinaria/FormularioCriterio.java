package mx.sicra.fx.maquinaria;

import java.util.Optional;
import javafx.beans.binding.Bindings;
import javafx.beans.binding.StringBinding;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import mx.sicra.core.maquinaria.CriterioMtto;
import mx.sicra.core.maquinaria.PlanesServicio;
import mx.sicra.core.servicio.ErrorNegocio;

/**
 * Cuándo vence un servicio (cada horas/km, cada meses, márgenes de aviso), validado en vivo con
 * {@link PlanesServicio#validar(CriterioMtto, Boolean)}. Lo usan el plan de un equipo y el renglón de un perfil.
 */
public class FormularioCriterio {

    private final StringProperty uso = new SimpleStringProperty(this, "uso", "");
    private final StringProperty meses = new SimpleStringProperty(this, "meses", "");
    private final StringProperty margenUso = new SimpleStringProperty(this, "margenUso", "");
    private final StringProperty margenDias = new SimpleStringProperty(this, "margenDias", "");
    /** {@code true}/{@code false}: el equipo tiene medidor o no; {@code null}: un perfil. */
    private final ObjectProperty<Boolean> conMedidor = new SimpleObjectProperty<>(this, "conMedidor");
    private final StringBinding mensaje;

    public FormularioCriterio() {
        mensaje = Bindings.createStringBinding(() -> {
            if (vacio()) {
                return "";
            }
            try {
                PlanesServicio.validar(capturado(), conMedidor.get());
                return "";
            } catch (ErrorNegocio e) {
                return e.getMessage();
            }
        }, uso, meses, margenUso, margenDias, conMedidor);
    }

    public void cargar(CriterioMtto c) {
        uso.set(c == null || c.intervaloUso() == null ? "" : FormularioEquipo.texto(c.intervaloUso()));
        meses.set(c == null || c.intervaloMeses() == null ? "" : String.valueOf(c.intervaloMeses()));
        margenUso.set(c == null || c.margenUso() == null ? "" : FormularioEquipo.texto(c.margenUso()));
        margenDias.set(c == null || c.margenDias() == null ? "" : String.valueOf(c.margenDias()));
    }

    /** Nada capturado (aún no se avisa nada). */
    public boolean vacio() {
        return uso.get().isBlank() && meses.get().isBlank() && margenUso.get().isBlank() && margenDias.get().isBlank();
    }

    CriterioMtto capturado() {
        return new CriterioMtto(decimal(uso.get()), entero(meses.get()), decimal(margenUso.get()),
                entero(margenDias.get()));
    }

    /** Validado y normalizado; vacío si aún no es válido. */
    public Optional<CriterioMtto> criterio() {
        try {
            return Optional.of(PlanesServicio.validar(capturado(), conMedidor.get()));
        } catch (ErrorNegocio | NumberFormatException e) {
            return Optional.empty();
        }
    }

    private static Double decimal(String s) {
        return s == null || s.isBlank() ? null : Double.valueOf(s.trim().replace(",", ""));
    }

    private static Integer entero(String s) {
        return s == null || s.isBlank() ? null : Integer.valueOf(s.trim());
    }

    public StringProperty usoProperty() { return uso; }
    public StringProperty mesesProperty() { return meses; }
    public StringProperty margenUsoProperty() { return margenUso; }
    public StringProperty margenDiasProperty() { return margenDias; }
    public ObjectProperty<Boolean> conMedidorProperty() { return conMedidor; }
    /** Vacío si está bien (o si aún no se captura nada). */
    public StringBinding mensajeProperty() { return mensaje; }
}
