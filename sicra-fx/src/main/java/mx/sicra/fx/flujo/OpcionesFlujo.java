package mx.sicra.fx.flujo;

import java.awt.Window;
import java.util.Set;

/**
 * Lo que la pantalla de Flujo de efectivo recibe de quien la abre.
 *
 * @param idEmpresa  empresa activa: los «otros movimientos» son de la empresa, comunes a todos los escenarios
 * @param anfitrion  lo que sigue viviendo en la aplicación (reportes, plantillas, IA); null = sin esas funciones
 * @param alCerrar   al cerrarse la ventana, en el hilo de Swing; puede ser null
 */
public record OpcionesFlujo(int idEmpresa, String razonSocial, Anfitrion anfitrion, Runnable alCerrar) {

    /** Partes opcionales del reporte PDF (la tabla del resumen va siempre). */
    public enum ParteReporte {
        GRAFICO_SALDO("Gráficos", "Saldo de efectivo (posición de caja)", true),
        GRAFICO_NETO("Gráficos", "Flujo neto por periodo", false),
        GRAFICO_INGRESO_EGRESO("Gráficos", "Ingresos vs egresos por periodo", false),
        GRAFICO_CATEGORIA("Gráficos", "Composición del gasto por categoría", false),
        GRAFICO_ACUMULADO("Gráficos", "Ingreso vs gasto acumulado", false),
        CEDULA_INGRESOS("Cédulas", "1 · Ingresos por cosecha", false),
        CEDULA_MOVIMIENTOS("Cédulas", "2 · Otros movimientos de la empresa", false),
        CEDULA_GASTO_REAL("Cédulas", "3 · Gastos reales por fuente (hasta el corte)", false),
        CEDULA_OVERHEAD("Cédulas", "4 · Overhead distribuible (tasa semanal)", false),
        CEDULA_DIRECTO_AREA("Cédulas", "5 · Gasto directo por área (protocolo)", false),
        CEDULA_SIEMBRAS("Cédulas", "6 · Siembras planificadas (detalle e ingreso)", false),
        CEDULA_INSUMOS("Cédulas", "7 · Insumos a utilizar en el periodo", false),
        CEDULA_DESGLOSE("Cédulas", "8 · Desglose del gasto por categoría y periodo", false),
        CEDULA_COMPRAS("Cédulas", "9 · Insumos a comprar por periodo (material)", false),
        ANEXO_PLANTILLAS("Anexos", "Plantilla(s) de protocolo usada(s)", false),
        ANEXO_ASESOR_IA("Anexos", "Asesor financiero (IA): la interpretación marcada o la última", false);

        private final String grupo;
        private final String texto;
        private final boolean porDefecto;

        ParteReporte(String grupo, String texto, boolean porDefecto) {
            this.grupo = grupo;
            this.texto = texto;
            this.porDefecto = porDefecto;
        }

        public String grupo() {
            return grupo;
        }

        public String texto() {
            return texto;
        }

        public boolean porDefecto() {
            return porDefecto;
        }
    }

    /** Todo se llama en el hilo de Swing, con la ventana de Flujo como dueña. */
    public interface Anfitrion {

        /** Genera el PDF del escenario (guardado) con esas partes y lo muestra en el visor. */
        void pdf(Window w, int idEscenario, Set<ParteReporte> partes);

        /** Pide dónde guardar y exporta el flujo del escenario a Excel. */
        void excel(Window w, int idEscenario);

        /** Catálogo de plantillas de protocolo (modal); {@code alCerrar} al regresar (el costo pudo cambiar). */
        void plantillas(Window w, Runnable alCerrar);

        /** {@code true} si la IA está habilitada y configurada. */
        boolean iaHabilitada();

        /**
         * Genera, verifica y guarda una interpretación financiera del escenario (con su aviso de espera);
         * {@code alTerminar} solo si se guardó.
         */
        void asesorIA(Window w, int idEscenario, String cultivo, Runnable alTerminar);
    }
}
