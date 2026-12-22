package mx.sicra.fx.maquinaria;

import java.time.LocalDate;
import java.util.List;
import java.util.function.Supplier;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyIntegerProperty;
import javafx.beans.property.ReadOnlyIntegerWrapper;
import javafx.beans.property.SimpleObjectProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import mx.sicra.core.maquinaria.LecturasServicio.Captura;
import mx.sicra.core.maquinaria.LecturasServicio.EquipoMedible;

/**
 * Estado de la captura de lecturas por fecha (sin pantalla): la fecha, una fila por equipo medible y los conteos
 * que habilitan «Guardar lecturas». Revisa con {@link mx.sicra.core.maquinaria.SerieLecturas}, igual que el servicio.
 */
public class CapturaLecturas {

    private final ObjectProperty<LocalDate> fecha = new SimpleObjectProperty<>(this, "fecha");
    private final ObservableList<FilaCaptura> filas = FXCollections.observableArrayList();
    private final ReadOnlyIntegerWrapper capturadas = new ReadOnlyIntegerWrapper(this, "capturadas");
    private final ReadOnlyIntegerWrapper conError = new ReadOnlyIntegerWrapper(this, "conError");
    private final Supplier<LocalDate> hoy;

    public CapturaLecturas() {
        this(LocalDate::now);
    }

    CapturaLecturas(Supplier<LocalDate> hoy) {
        this.hoy = hoy;
        fecha.set(hoy.get());
        fecha.addListener((o, a, f) -> revisarTodas());
    }

    /** Carga los equipos con la captura vacía. */
    public void cargar(List<EquipoMedible> medibles) {
        filas.setAll(medibles.stream().map(m -> {
            FilaCaptura f = new FilaCaptura(m);
            f.nuevaProperty().addListener((o, a, n) -> {
                f.revisar(fecha.get(), hoy.get());
                contar();
            });
            return f;
        }).toList());
        revisarTodas();
    }

    /** Borra lo capturado (las filas se quedan). */
    public void limpiar() {
        filas.forEach(f -> f.nuevaProperty().set(null));
    }

    private void revisarTodas() {
        filas.forEach(f -> f.revisar(fecha.get(), hoy.get()));
        contar();
    }

    private void contar() {
        capturadas.set((int) filas.stream().filter(FilaCaptura::capturada).count());
        conError.set((int) filas.stream().filter(FilaCaptura::conError).count());
    }

    /** Lo que se guarda: las filas con lectura. */
    public List<Captura> capturas() {
        return filas.stream().filter(FilaCaptura::capturada)
                .map(f -> new Captura(f.medible().equipo().id(), f.nuevaProperty().get().doubleValue())).toList();
    }

    public boolean guardable() {
        return capturadas.get() > 0 && conError.get() == 0 && fecha.get() != null;
    }

    public ObjectProperty<LocalDate> fechaProperty() { return fecha; }
    public ObservableList<FilaCaptura> filas() { return filas; }
    public ReadOnlyIntegerProperty capturadasProperty() { return capturadas.getReadOnlyProperty(); }
    public ReadOnlyIntegerProperty conErrorProperty() { return conError.getReadOnlyProperty(); }
}
