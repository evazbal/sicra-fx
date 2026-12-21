package mx.sicra.core.nutricion;

import java.util.ArrayList;
import java.util.List;

/**
 * Química de la solución de una aplicación: CE y pH estimados, solubilidad, riesgo de precipitación y balance
 * iónico / antagonismos. Fuente única: {@code Procesos.CalculadoraNutricional} de Pineapple delega aquí (pantalla,
 * impresión, versión móvil, mezcla objetivo). Misma aritmética en {@code float} y mismos textos de siempre.
 */
public final class QuimicaSolucion {

    private QuimicaSolucion() {
    }

    /**
     * Un insumo de la mezcla y los kg que lleva. {@code composicion} en {@code null} = sin datos de nutrientes (no
     * cuenta en precipitación ni balance iónico, sí en CE, pH y solubilidad).
     */
    public record Componente(String nombre, Composicion composicion, int gradoProteccion, float ce1gL,
            float ph1Porciento, float solubilidadMax, float kg) {
    }

    /**
     * Carga eléctrica NETA (cationes − aniones) en meq por kg de un insumo, con la MISMA química del
     * balance iónico de {@link #analizarRelacionesIonicas} (cationes libres K/Ca/Mg descontando
     * quelatados, NH4, Na; aniones NO3, H2PO4, SO4, Cl, HCO3; N sin desglose = 100% nitrato; urea
     * neutra). Para la calculadora de mezcla objetivo: un valor ≈ 0 indica sales con sus iones
     * balanceados; lejos de 0 indica contraiones no declarados o fuentes desbalanceadas. No depende
     * del volumen (es por kg de producto).
     */
    public static double cargaNetaMeqPorKg(Composicion nut, int gradoProteccion) {
        if (nut == null) return 0;
        final float PA_N = 14.0f, PA_K = 39.1f, PA_Ca = 40.08f, PA_Mg = 24.3f,
                PA_S = 32.06f, PA_P = 30.97f, PA_Cl = 35.45f, PA_Na = 22.99f, PA_HCO3 = 61.0f;
        double g = 1000.0; // 1 kg de producto
        double molK = g * (nut.kElemental()  / 100.0) / PA_K;
        double molCa = g * (nut.caElemental() / 100.0) / PA_Ca;
        double molMg = g * (nut.mgElemental() / 100.0) / PA_Mg;
        double molS = g * (nut.s()  / 100.0) / PA_S;
        double molP = g * (nut.pElemental() / 100.0) / PA_P;
        double molCl = g * (nut.cl() / 100.0) / PA_Cl;
        double molNa = g * (nut.na() / 100.0) / PA_Na;
        double molHCO3 = g * (nut.hco3() / 100.0) / PA_HCO3;
        double molN = g * (nut.n() / 100.0) / PA_N;
        double sumaFracN = nut.nNo3() + nut.nNh4() + nut.nUreico();
        double molNO3, molNH4;
        if (molN > 0 && sumaFracN < 1f) { molNO3 = molN; molNH4 = 0; } // sin desglose → 100% nitrato
        else { molNO3 = molN * (nut.nNo3() / 100.0); molNH4 = molN * (nut.nNh4() / 100.0); }
        boolean prot = gradoProteccion > 0;   // quelatado: K/Ca/Mg no cuentan como cationes libres
        double cationes = (prot ? 0 : molK) + (prot ? 0 : molCa * 2) + (prot ? 0 : molMg * 2) + molNH4 + molNa;
        double aniones = molNO3 + molP + molS * 2 + molCl + molHCO3;
        return (cationes - aniones) * 1000.0;   // mol→mmol ⇒ meq por kg
    }

    // Constantes de solubilidad promedio (g/L) a 20-25°C si no se especifica en DB
    private static final float SOLUBILIDAD_DEFAULT = 300.0f;

    /**
     * Calcula la Conductividad Eléctrica Total estimada de la mezcla.
     * Modelo aditivo lineal simple (aproximación).
     *
     * @param mezcla      insumos de la mezcla con sus kg
     * @param volumenAgua Volumen de agua en Litros
     * @param ceAgua      CE del agua base en dS/m
     * @return CE Total estimada en dS/m
     */
    public static float calcularCETotal(List<Componente> mezcla, float volumenAgua, float ceAgua) {
        float ceAporte = 0.0f;

        for (Componente insumo : mezcla) {
            float cantidadKg = insumo.kg();
            float concentracionGL = (cantidadKg * 1000) / volumenAgua;

            // CE aportada = Concentración (g/L) * CE_1g_L (dS/m)
            // Si no tiene CE definida, usar promedio (ej: 1.0)?? Mejor avisar o usar 0.
            float ceUnit = insumo.ce1gL();
            if (ceUnit > 0) {
                ceAporte += (concentracionGL * ceUnit);
            }
        }
        return ceAgua + ceAporte;
    }

    /**
     * Verifica si algún insumo supera su límite de solubilidad en la mezcla.
     * 
     * @param mezcla      Lista de insumos y cantidades
     * @param volumenAgua Volumen de agua en Litros
     * @return Lista de mensajes se alerta (vacía si todo OK)
     */
    public static List<String> verificarSolubilidad(List<Componente> mezcla, float volumenAgua) {
        ArrayList<String> alertas = new ArrayList<>();

        for (Componente insumo : mezcla) {
            float cantidadKg = insumo.kg();
            float concentracionGL = (cantidadKg * 1000) / volumenAgua;
            float limite = insumo.solubilidadMax();

            if (limite <= 0)
                limite = SOLUBILIDAD_DEFAULT; // Fallback

            if (concentracionGL > limite) {
                alertas.add("ALERTA: " + insumo.nombre() + " excede solubilidad (" +
                        String.format("%.2f", concentracionGL) + " g/L > " + limite + " g/L)");
            }
        }
        return alertas;
    }

    public static List<String> analizarMezclaCompleta(List<Componente> mezcla, float volumenAgua) {
        ArrayList<String> alertas = new ArrayList<>();

        float g_Ca_libre = 0;
        float g_P_libre = 0;
        float g_S_libre = 0;

        for (Componente insumo : mezcla) {
            float cantidadKg = insumo.kg();
            Composicion nut = insumo.composicion();

            if (nut != null) {
                float g_Total = cantidadKg * 1000f;
                float ca_part = (g_Total * (nut.caElemental() / 100f));
                float p_part = (g_Total * (nut.pElemental() / 100f));
                float s_part = (g_Total * (nut.s() / 100f));

                // Solo sumar a la cubeta de "Riesgo Físico" si NO están protegidos (Grado 0)
                if (insumo.gradoProteccion() == 0) {
                    g_Ca_libre += ca_part;
                    g_P_libre += p_part;
                    g_S_libre += s_part;
                }
            }
        }

        // Concentraciones libres (con riesgo de precipitación) en mmol/L
        // PA_Ca = 40.08, PA_P = 30.97, PA_S = 32.06
        float mgL_Ca = (g_Ca_libre / volumenAgua) * 1000f;
        float mgL_P = (g_P_libre / volumenAgua) * 1000f;
        float mgL_S = (g_S_libre / volumenAgua) * 1000f;

        float mmolL_Ca = mgL_Ca / 40.08f;
        float mmolL_P = mgL_P / 30.97f;
        float mmolL_S = mgL_S / 32.06f;

        // Limite interaccion Fosfato de Calcio
        // Límite fijado por el usuario: Equivalente a 6.5 kg de MAP Técnico (12-61-0)
        // en 5000 L de agua. El MAP aporta 61% de P2O5; se convierte a P ELEMENTAL
        // (× F_P2O5_P) porque mgL_P se calcula en elemental (getPElemental). Antes el
        // límite quedaba en P2O5 (~793) frente a un valor en P elemental -> casi nunca disparaba.
        float mgL_P_limite = (6.5f * 1000f * (61f / 100f) * Composicion.F_P2O5_P) / 5000f * 1000f; // ~346 mg/L de P elemental

        // Se alerta sólo si hay una presencia significativa de Calcio (ej. > 10 mg/L)
        if (mgL_Ca > 10.0f) {
            if (mgL_P > mgL_P_limite) {
                alertas.add(
                        "ALTA probabilidad de precipitación (Calcio + Fosfatos). Límite excedido (> 6.5 kg MAP / 5000 L). Baje concentración o use dos tanques separados.");
            } else if (mgL_P > (mgL_P_limite * 0.8f)) {
                // Alerta preventiva si llega al 80% del límite
                alertas.add(
                        "Precaución: Concentraciones límite de Fosfato y Calcio (Cerca de 6.5 kg MAP / 5000 L). MANTENGA el pH de la mezcla bajo 5.8 estrictamente.");
            }
        }

        // Limite interaccion Yeso (CaSO4)
        // La solubilidad de CaSO4 permite concentraciones altas. Consideramos riesgo si
        // producto supera ~500 a 1000.
        float productoCaS = mmolL_Ca * mmolL_S;
        if (productoCaS > 1000) {
            alertas.add("Riesgo de formación de Yeso (Calcio y Sulfatos muy elevados).");
        }

        return alertas;
    }

    /**
     * Estima el pH de la mezcla usando promedio ponderado de protones [H+].
     * NOTA: Es una aproximación para ácidos/bases fuertes, no considera el efecto
     * buffer.
     * 
     * @param mezcla      Insumos de la mezcla con sus kg
     * @param volumenAgua Litros de agua
     * @param phAgua      pH inicial del agua
     * @return pH estimado
     */
    public static float estimarPH(List<Componente> mezcla, float volumenAgua, float phAgua) {
        double molesH_agua = volumenAgua * Math.pow(10, -phAgua);
        double molesH_total = molesH_agua;

        for (Componente insumo : mezcla) {
            float cantidadKg = insumo.kg();
            float phInsumo = insumo.ph1Porciento();

            // Si pH insumo es 0 o muy neutro (6.5-7.5), ignorar o asumir neutro
            if (phInsumo <= 0)
                continue;

            // 1% sol = 10g/L. pH reportado es a esa concentración.
            // 10g insumo en 1L generan 10^(-pH) moles de H+.
            // 1kg (1000g) insumo genera 100 * 10^(-pH) moles de H+.
            double molesH_por_kg = 100 * Math.pow(10, -phInsumo);
            molesH_total += (cantidadKg * molesH_por_kg);
        }

        double concentracionH_final = molesH_total / volumenAgua;
        if (concentracionH_final <= 0)
            return 7.0f;
        return (float) -Math.log10(concentracionH_final);
    }

    /**
     * Analiza relaciones iónicas básicas para Piña.
     * 
     * @param mezcla
     * @param volumenAgua
     * @return Lista de observaciones sobre balances
     */
    public static List<String> analizarRelacionesIonicas(List<Componente> mezcla, float volumenAgua) {
        ArrayList<String> analisis = new ArrayList<>();

        // Pesos Atómicos
        final float PA_N = 14.0f;
        final float PA_K = 39.1f;
        final float PA_Ca = 40.08f;
        final float PA_Mg = 24.3f;
        final float PA_S = 32.06f;
        final float PA_P = 30.97f;
        final float PA_Cl = 35.45f;
        final float PA_Na = 22.99f;

        // Cargas para meq (Valencia)
        final int VAL_K = 1;
        final int VAL_Ca = 2;
        final int VAL_Mg = 2;
        final int VAL_NH4 = 1;
        final int VAL_Na = 1;

        final int VAL_NO3 = 1;
        final int VAL_H2PO4 = 1; // Asumiendo pH ~5.5-6.5 domina H2PO4-
        final int VAL_SO4 = 2;
        final int VAL_Cl = 1;
        final int VAL_HCO3 = 1;

        float mol_N = 0, mol_K = 0, mol_Ca = 0, mol_Mg = 0;
        float mol_NO3 = 0, mol_NH4 = 0, mol_Urea = 0, mol_S = 0, mol_P = 0, mol_Cl = 0, mol_Na = 0, mol_HCO3 = 0;

        float ppm_Mg_protegido = 0;
        float ppm_Zn_protegido = 0, ppm_Fe_protegido = 0;
        float ppm_B_protegido = 0;

        // Macrocationes que vienen QUELATADOS/COMPLEJADOS (gradoProteccion > 0): no son iones
        // minerales libres (la carga la lleva el ligando orgánico / el complejo suele ser
        // aniónico), así que NO deben contar como cationes libres en el balance eléctrico.
        // Se restan de los moles usados en el balance, pero NO de los totales (ppm, relaciones
        // agronómicas por masa y antagonismos siguen usando el contenido total).
        float mol_K_protegido = 0, mol_Ca_protegido = 0, mol_Mg_protegido = 0;
        boolean hayInsumoNSinDesglose = false; // algún insumo con N pero sin desglose de formas

        for (Componente insumo : mezcla) {
            float cantidadKg = insumo.kg(); // Kg aplicados
            Composicion nut = insumo.composicion();

            if (nut != null) {
                float g_Total = cantidadKg * 1000;

                // Moles elementales (Principalmente cationes/aniones conocidos)
                mol_N += (g_Total * (nut.n() / 100)) / PA_N;
                mol_K += (g_Total * (nut.kElemental() / 100)) / PA_K;
                mol_Ca += (g_Total * (nut.caElemental() / 100)) / PA_Ca;
                mol_Mg += (g_Total * (nut.mgElemental() / 100)) / PA_Mg;
                mol_S += (g_Total * (nut.s() / 100)) / PA_S;
                mol_P += (g_Total * (nut.pElemental() / 100)) / PA_P;

                if (insumo.gradoProteccion() > 0) {
                    ppm_Mg_protegido += (g_Total * (nut.mgElemental() / 100)) / volumenAgua * 1000f;
                    ppm_Zn_protegido += (g_Total * (nut.zn() / 100)) / volumenAgua * 1000f;
                    ppm_Fe_protegido += (g_Total * (nut.fe() / 100)) / volumenAgua * 1000f;
                    ppm_B_protegido += (g_Total * (nut.b() / 100))  / volumenAgua * 1000f;

                    // Mismos cationes, pero en moles, para descontarlos del balance eléctrico.
                    mol_K_protegido  += (g_Total * (nut.kElemental()  / 100)) / PA_K;
                    mol_Ca_protegido += (g_Total * (nut.caElemental() / 100)) / PA_Ca;
                    mol_Mg_protegido += (g_Total * (nut.mgElemental() / 100)) / PA_Mg;
                }

                // Moles Iónicos del Nitrógeno: las fracciones Nítrica/Amoniacal/Ureica
                // se capturan como % DEL N TOTAL del insumo (suman ~100%), NO como % del
                // peso del producto. Por eso se reparten sobre los moles de N de ESTE insumo.
                float molN_insumo = (g_Total * (nut.n() / 100)) / PA_N;
                float sumaFracN  = nut.nNo3() + nut.nNh4() + nut.nUreico();
                if (molN_insumo > 0 && sumaFracN < 1f) {
                    // N declarado pero SIN desglose de formas en ESTE insumo: se asume 100% nitrato
                    // (lo más común en fertirriego: KNO3, Ca(NO3)2...). Fallback POR INSUMO: así su N
                    // no queda fuera del balance aunque otros insumos sí tengan sus fracciones.
                    mol_NO3 += molN_insumo;
                    hayInsumoNSinDesglose = true;
                } else {
                    mol_NO3  += molN_insumo * (nut.nNo3()    / 100f); // NO3- (anión)
                    mol_NH4  += molN_insumo * (nut.nNh4()    / 100f); // NH4+ (catión)
                    mol_Urea += molN_insumo * (nut.nUreico() / 100f); // urea (neutra, fuera del balance)
                }

                mol_Cl += (g_Total * (nut.cl() / 100)) / PA_Cl;
                mol_Na += (g_Total * (nut.na() / 100)) / PA_Na;
                // Bicarbonatos suelen darse en meq/L directamente en análisis, pero si viene %
                // peso asumiremos como ion HCO3 (PA ~61)
                mol_HCO3 += (g_Total * (nut.hco3() / 100)) / 61.0f;
            }
        }

        // Urea no es un ión (no aporta carga eléctrica): mol_Urea solo cuenta para el N Total.
        // El N de cada insumo ya se repartió por sus fracciones en el bucle; los insumos con N
        // pero SIN desglose se asumieron 100% nitrato ahí mismo (fallback POR INSUMO), de modo
        // que su N nunca queda fuera del balance.
        boolean hayNSinDesglose = hayInsumoNSinDesglose;
        if (hayNSinDesglose) {
            analisis.add(
                    "[Info] Algún insumo con N no tiene desglose de formas (nítrico/amoniacal/ureico); su N se asumió 100% nitrato. Captúralo para mayor precisión del balance.");
        }

        // --- 1. CALCULOS meq/L (Milis moles por valencia / L) ---
        // mMol = mol * 1000. meq = mMol * valencia.
        // En L: meq/L = (mol * 1000 * val) / VolumenAgua

        // Para el balance se usan solo los cationes LIBRES (se descuentan los quelatados).
        float meq_K = ((mol_K - mol_K_protegido) * 1000 * VAL_K) / volumenAgua;
        float meq_Ca = ((mol_Ca - mol_Ca_protegido) * 1000 * VAL_Ca) / volumenAgua;
        float meq_Mg = ((mol_Mg - mol_Mg_protegido) * 1000 * VAL_Mg) / volumenAgua;
        float meq_NH4 = (mol_NH4 * 1000 * VAL_NH4) / volumenAgua;
        float meq_Na = (mol_Na * 1000 * VAL_Na) / volumenAgua;

        float sumaCationes = meq_K + meq_Ca + meq_Mg + meq_NH4 + meq_Na;

        float meq_NO3 = (mol_NO3 * 1000 * VAL_NO3) / volumenAgua;
        float meq_H2PO4 = (mol_P * 1000 * VAL_H2PO4) / volumenAgua;
        float meq_SO4 = (mol_S * 1000 * VAL_SO4) / volumenAgua;
        float meq_Cl = (mol_Cl * 1000 * VAL_Cl) / volumenAgua;
        float meq_HCO3 = (mol_HCO3 * 1000 * VAL_HCO3) / volumenAgua;

        float sumaAniones = meq_NO3 + meq_H2PO4 + meq_SO4 + meq_Cl + meq_HCO3;

        // Balance Eléctrico:
        if (sumaCationes > 0 || sumaAniones > 0) {
            float errorBalance = Math.abs(sumaCationes - sumaAniones) / ((sumaCationes + sumaAniones) / 2) * 100;
            if (errorBalance > 15.0f) {
                // Las causas se adaptan al caso: solo se menciona el N si de verdad hay N sin
                // desglosar, y se señala el lado que pesa más (faltan aniones vs faltan cationes).
                ArrayList<String> causas = new ArrayList<>();
                if (hayNSinDesglose) {
                    causas.add("desglose de N (nítrico/amoniacal/ureico) incompleto en algún insumo que SÍ contiene N");
                }
                if (sumaCationes > sumaAniones) {
                    causas.add("aniones no capturados (p. ej. Cl o SO4 que acompañan al K/Ca/Mg de algún insumo)");
                } else {
                    causas.add("cationes no capturados en algún insumo");
                }
                causas.add("aportes iónicos del agua base no incluidos en el análisis");
                analisis.add(String.format(
                        "[Balance Eléctrico] Descompensado: Cationes(%.1f meq/L) vs Aniones(%.1f meq/L). Dif: %.1f%%. Causas probables: %s. No asuma Cl/Na si la mezcla no los declara, ni N en insumos sin N.",
                        sumaCationes, sumaAniones, errorBalance, String.join("; ", causas)));
            } else {
                analisis.add(String.format("[Balance Eléctrico] Bueno: Cationes(%.1f meq/L) vs Aniones(%.1f meq/L).",
                        sumaCationes, sumaAniones));
            }
        }

        // --- 2. RELACIONES QUÍMICAS DE LA SOLUCIÓN ---
        // Las relaciones agronómicas X/K (N/K, P/K, Ca/K, Mg/K, S/K) ya NO se evalúan aquí con
        // umbrales fijos: se comparan contra la BANDA DE DISEÑO del cultivo (tabla balancenutrientes)
        // en el semáforo y en el prompt de la IA, que es la referencia que le importa al cultivo.
        // Aquí quedan solo las relaciones de carácter químico (formas de N, antagonismos, balance).

        // NO3 / NH4 (Ideal Piña 70-80% NO3, 20-30% NH4)
        if ((mol_NO3 + mol_NH4) > 0) {
            float total_NAplicado = mol_NO3 + mol_NH4;
            float porcNO3 = (mol_NO3 / total_NAplicado) * 100;
            float porcNH4 = (mol_NH4 / total_NAplicado) * 100;

            if (porcNH4 > 35.0f) {
                analisis.add(String.format(
                        "[Relación N-NO3 / N-NH4] %.0f%% / %.0f%% -> ADVERTENCIA: Exceso de Amonio en la solución (>30%%). Puede causar toxicidad y antagonizar K, Ca y Mg.",
                        porcNO3, porcNH4));
            } else {
                analisis.add(String.format("[Relación N-NO3 / N-NH4] %.0f%% / %.0f%% -> ADECUADA.", porcNO3, porcNH4));
            }
        }

        // --- 3. ANTAGONISMOS HACIA MICROELEMENTOS ---
        // Se calculan las concentraciones en ppm (mg/L) para evaluar excesos que bloquean micros.
        float ppm_P = (mol_P * PA_P * 1000) / volumenAgua;
        float ppm_K = (mol_K * PA_K * 1000) / volumenAgua;
        float ppm_Ca = (mol_Ca * PA_Ca * 1000) / volumenAgua;

        if (ppm_P > 80.0f * Composicion.F_P2O5_P) { // umbral histórico 80 ppm P2O5 -> ~34.9 ppm P elemental
            if (ppm_Zn_protegido > 0.1f && ppm_Fe_protegido > 0.1f) {
                analisis.add(String.format("[Balanceado] Fósforo alto (%.1f ppm), pero el Zinc y Hierro están protegidos (Quelato/Complejo), evadiendo antagonismo asimilativo.", ppm_P));
            } else {
                analisis.add(String.format("[Antagonismo] Exceso de Fósforo (%.1f ppm). Puede bloquear fuertemente la absorción de microelementos, sobre todo Zinc (Zn) y Hierro (Fe). Se recomienda estrictamente usar microelementos en forma QUELATADA.", ppm_P));
            }
        }
        if (ppm_K > 350.0f * Composicion.F_K2O_K) { // umbral histórico 350 ppm K2O -> ~290.6 ppm K elemental
            if (ppm_Mg_protegido > 1.0f || ppm_B_protegido > 0.1f) {
                analisis.add(String.format("[Balanceado] Potasio altísimo (%.1f ppm), pero el Magnesio/Boro asimilan vía transporte orgánico protegido. Alerta de bloqueo mitigada.", ppm_K));
            } else {
                analisis.add(String.format("[Antagonismo] Exceso de Potasio (%.1f ppm). Fuerte competencia en la raíz, restringe significativamente la absorción de Boro (B), Magnesio (Mg) y Calcio (Ca). Considere aportes foliares o fuentes complejas/quelatadas.", ppm_K));
            }
        }
        if (ppm_Ca > 250.0f * Composicion.F_CaO_Ca) { // umbral histórico 250 ppm CaO -> ~178.7 ppm Ca elemental
            if (ppm_Fe_protegido > 0.1f || ppm_Zn_protegido > 0.1f) {
                analisis.add(String.format("[Balanceado] Calcio alto (%.1f ppm). Los microelementos evitan bloqueo al venir 100%% protegidos en complejos/quelatos orgánicos.", ppm_Ca));
            } else {
                analisis.add(String.format("[Antagonismo] Exceso de Calcio (%.1f ppm). Puede precipitar o bloquear la disponibilidad de Boro (B), Hierro (Fe), Zinc (Zn) y Manganeso (Mn). Es indispensable utilizar fuentes QUELATADAS para proteger los microelementos en tanque y suelo.", ppm_Ca));
            }
        }

        return analisis;
    }
}
