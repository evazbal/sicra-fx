package mx.sicra.fx.flujo;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import mx.sicra.core.flujo.FlujoEfectivoDAO.Concepto;
import mx.sicra.core.flujo.FlujoEfectivoDAO.Opcion;
import mx.sicra.core.flujo.FlujoEfectivoDAO.SiembraPlaneada;
import mx.sicra.core.flujo.FlujoEfectivoLogica;
import mx.sicra.core.flujo.FlujoEfectivoLogica.CosechaEstimada;
import mx.sicra.core.flujo.FlujoEfectivoLogica.MovimientoManual;
import mx.sicra.core.flujo.FlujoEfectivoLogica.Recurrencia;
import mx.sicra.core.flujo.GuardadoFlujo;

/**
 * Renglones editables de las fichas del flujo: cada uno envuelve el objeto del núcleo, lo expone como propiedades
 * para la tabla y lo vuelve a escribir con {@code aplicar()} al guardar. {@code huella()} resume lo capturado para
 * saber si hay cambios sin guardar. Cada renglón recuerda cómo estaba al leerse ({@code original}; {@code null} si es
 * nuevo): con eso se graba solo lo cambiado y se detecta si otra ventana lo cambió entretanto
 * ({@link GuardadoFlujo}).
 */
final class FilasFlujo {

    private FilasFlujo() {
    }

    static Opcion buscar(List<Opcion> l, int id) {
        for (Opcion o : l) {
            if (o.id() == id) {
                return o;
            }
        }
        return null;
    }

    private static int id(Opcion o) {
        return o == null ? 0 : o.id();
    }

    /** Otro ingreso o gasto de la empresa (común a todos los escenarios). */
    static final class Movimiento {
        final MovimientoManual m;
        final ObjectProperty<Concepto> concepto = new SimpleObjectProperty<>();
        final DoubleProperty monto = new SimpleDoubleProperty();
        final ObjectProperty<LocalDate> fecha = new SimpleObjectProperty<>();
        final ObjectProperty<Recurrencia> recurrencia = new SimpleObjectProperty<>();
        final ObjectProperty<LocalDate> fin = new SimpleObjectProperty<>();
        final BooleanProperty activo = new SimpleBooleanProperty();

        Movimiento(MovimientoManual m, List<Concepto> conceptos) {
            this.m = m;
            for (Concepto c : conceptos) {
                if (c.id == m.idConcepto) {
                    concepto.set(c);
                }
            }
            monto.set(m.monto);
            fecha.set(m.fecha);
            recurrencia.set(m.recurrencia == null ? Recurrencia.UNICA : m.recurrencia);
            fin.set(m.fechaFinRecurrencia);
            activo.set(m.activo);
            if (m.id > 0) {
                marcarGuardado();
            }
        }

        /** Cómo estaba al leerse o al guardarse por última vez; {@code null} = renglón nuevo. */
        MovimientoManual original;
        private String huellaBase = "";

        void marcarGuardado() {
            original = GuardadoFlujo.copia(m);
            huellaBase = huella();
        }

        boolean cambiado() {
            return original == null || !huella().equals(huellaBase);
        }

        javafx.beans.Observable[] propiedades() {
            return new javafx.beans.Observable[]{concepto, monto, fecha, recurrencia, fin, activo};
        }

        MovimientoManual aplicar(int idEmpresa) {
            Concepto c = concepto.get();
            m.idEmpresa = idEmpresa;
            m.idConcepto = c == null ? 0 : c.id;
            m.esGasto = c != null && "GASTO".equalsIgnoreCase(c.tipo);
            m.concepto = c == null ? null : c.nombre;
            m.monto = monto.get();
            m.fecha = fecha.get();
            m.recurrencia = recurrencia.get() == null ? Recurrencia.UNICA : recurrencia.get();
            m.fechaFinRecurrencia = fin.get();
            m.activo = activo.get();
            return m;
        }

        String huella() {
            return Objects.hash(concepto.get() == null ? 0 : concepto.get().id, monto.get(), fecha.get(),
                    recurrencia.get(), fin.get(), activo.get()) + "";
        }
    }

    /** Cosecha estimada de una melga del escenario. */
    static final class Cosecha {
        final CosechaEstimada c;
        final ObjectProperty<Opcion> unidad = new SimpleObjectProperty<>();
        final DoubleProperty rendimiento = new SimpleDoubleProperty();
        final DoubleProperty precio = new SimpleDoubleProperty();
        final DoubleProperty merma = new SimpleDoubleProperty();
        final BooleanProperty incluir = new SimpleBooleanProperty();

        Cosecha(CosechaEstimada c, List<Opcion> unidades) {
            this.c = c;
            unidad.set(buscar(unidades, c.idUnidadCosecha));
            rendimiento.set(c.rendimientoPorPlanta);
            precio.set(c.precioPorUnidad);
            merma.set(c.mermaPct);
            incluir.set(c.incluir);
            marcarGuardado();
        }

        /** Cómo estaba al leerse o al guardarse por última vez. */
        CosechaEstimada original;
        private String huellaBase = "";

        void marcarGuardado() {
            original = GuardadoFlujo.copia(c);
            huellaBase = huella();
        }

        boolean cambiado() {
            return !huella().equals(huellaBase);
        }

        javafx.beans.Observable[] propiedades() {
            return new javafx.beans.Observable[]{unidad, rendimiento, precio, merma, incluir};
        }

        CosechaEstimada aplicar() {
            c.idUnidadCosecha = id(unidad.get());
            c.rendimientoPorPlanta = rendimiento.get();
            c.precioPorUnidad = precio.get();
            c.mermaPct = merma.get();
            c.incluir = incluir.get();
            return c;
        }

        /** Ingreso con lo capturado en pantalla (la regla única del núcleo). */
        double ingreso() {
            return FlujoEfectivoLogica.ingreso(incluir.get(), c.plantas, rendimiento.get(), merma.get(), precio.get());
        }

        /** El ingreso como enlace: la columna se actualiza sola al capturar (sin reconstruir la tabla). */
        final javafx.beans.binding.DoubleBinding ingreso = javafx.beans.binding.Bindings.createDoubleBinding(
                this::ingreso, incluir, rendimiento, merma, precio);

        String huella() {
            return Objects.hash(id(unidad.get()), rendimiento.get(), precio.get(), merma.get(), incluir.get()) + "";
        }
    }

    /** Área a sembrar dentro del periodo del escenario. */
    static final class Siembra {
        final SiembraPlaneada s;
        final ObjectProperty<Opcion> cultivo = new SimpleObjectProperty<>();
        final ObjectProperty<Opcion> lote = new SimpleObjectProperty<>();
        final StringProperty identificacion = new SimpleStringProperty();
        final DoubleProperty superficie = new SimpleDoubleProperty();
        final DoubleProperty plantas = new SimpleDoubleProperty();
        final ObjectProperty<LocalDate> siembra = new SimpleObjectProperty<>();
        final ObjectProperty<LocalDate> induccion = new SimpleObjectProperty<>();
        final ObjectProperty<Opcion> unidad = new SimpleObjectProperty<>();
        final DoubleProperty rendimiento = new SimpleDoubleProperty();
        final DoubleProperty precio = new SimpleDoubleProperty();
        final DoubleProperty merma = new SimpleDoubleProperty();
        final BooleanProperty incluir = new SimpleBooleanProperty();
        final ObjectProperty<Opcion> protocolo = new SimpleObjectProperty<>();

        Siembra(SiembraPlaneada s, Catalogos k) {
            this.s = s;
            cultivo.set(buscar(k.cultivos(), s.idCultivo));
            lote.set(buscar(k.lotes(), s.idLote));
            identificacion.set(s.identificacion == null ? "" : s.identificacion);
            superficie.set(s.superficie);
            plantas.set(s.plantas);
            siembra.set(s.fechaSiembra);
            induccion.set(s.fechaInduccion);
            unidad.set(buscar(k.unidades(), s.idUnidadCosecha));
            rendimiento.set(s.rendimientoPorPlanta);
            precio.set(s.precioPorUnidad);
            merma.set(s.mermaPct);
            incluir.set(s.incluir);
            protocolo.set(buscar(k.plantillas(), s.idProtocolo));
            if (s.id > 0) {
                marcarGuardado();
            }
        }

        /** Cómo estaba al leerse o al guardarse por última vez; {@code null} = renglón nuevo. */
        SiembraPlaneada original;
        private String huellaBase = "";

        void marcarGuardado() {
            original = GuardadoFlujo.copia(s);
            huellaBase = huella();
        }

        boolean cambiado() {
            return original == null || !huella().equals(huellaBase);
        }

        javafx.beans.Observable[] propiedades() {
            return new javafx.beans.Observable[]{cultivo, lote, identificacion, superficie, plantas, siembra, induccion,
                unidad, rendimiento, precio, merma, incluir, protocolo};
        }

        SiembraPlaneada aplicar(int idEscenario) {
            s.idEscenario = idEscenario;
            s.idCultivo = id(cultivo.get());
            s.idLote = id(lote.get());
            s.identificacion = identificacion.get() == null ? "" : identificacion.get().trim();
            s.superficie = superficie.get();
            s.plantas = plantas.get();
            s.fechaSiembra = siembra.get();
            s.fechaInduccion = induccion.get();
            s.idUnidadCosecha = id(unidad.get());
            s.rendimientoPorPlanta = rendimiento.get();
            s.precioPorUnidad = precio.get();
            s.mermaPct = merma.get();
            s.incluir = incluir.get();
            s.idProtocolo = id(protocolo.get());
            return s;
        }

        String huella() {
            return Objects.hash(id(cultivo.get()), id(lote.get()), identificacion.get(), superficie.get(),
                    plantas.get(), siembra.get(), induccion.get(), id(unidad.get()), rendimiento.get(), precio.get(),
                    merma.get(), incluir.get(), id(protocolo.get())) + "";
        }
    }

    /**
     * Catálogos de la pantalla. {@code lotes} empieza con «(sin lote)» (id 0) y {@code plantillas} con «(Heredar del
     * escenario)» (id 0), los valores de las siembras que no los fijan.
     */
    record Catalogos(List<Opcion> cultivos, List<Opcion> unidades, List<Opcion> lotes, List<Opcion> plantillas,
            List<Concepto> conceptos) {
    }
}
