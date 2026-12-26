package mx.sicra.core.auditoria;

import java.util.ArrayList;
import java.util.List;

/**
 * Catálogo ÚNICO de las tablas que deja la bitácora de auditoría: su clave técnica (la que se guarda en
 * {@code auditoria.tabla}), el nombre para el usuario y el módulo donde se captura. Lo usan la pantalla, su filtro y el
 * PDF. Una tabla que no está aquí se muestra con su clave técnica (no se pierde nada).
 */
public record TablaAuditada(String clave, String nombre, String modulo) {

    /** En el orden en que se ofrecen en el filtro: por módulo. */
    public static final List<TablaAuditada> TODAS = List.of(
            new TablaAuditada("lotes", "Lotes", "Lotes"),
            new TablaAuditada("melgas", "Melgas", "Lotes"),
            new TablaAuditada("contratosrenta", "Contratos de renta", "Lotes"),
            new TablaAuditada("rentapredios", "Rentas de predios", "Lotes"),
            new TablaAuditada("actividadmelgas", "Actividades de campo", "Eventos"),
            new TablaAuditada("movil_actividad_reportada", "Actividades reportadas desde el móvil", "Eventos"),
            new TablaAuditada("actividades_distribuibles", "Gastos distribuibles", "Gastos distribuibles"),
            new TablaAuditada("aplicaciones", "Aplicaciones", "Programa de nutrición"),
            new TablaAuditada("ordentecnica", "Órdenes técnicas", "Programa de nutrición"),
            new TablaAuditada("insumos", "Insumos", "Insumos"),
            new TablaAuditada("precioinsumos", "Precios de insumos", "Insumos"),
            new TablaAuditada("cat_ingrediente_activo", "Ingredientes activos", "Insumos"),
            new TablaAuditada("entradaalmacen", "Entradas de almacén", "Almacén"),
            new TablaAuditada("salidaalmacen", "Salidas a campo", "Almacén"),
            new TablaAuditada("traspaso_almacen", "Traspasos entre almacenes", "Almacén"),
            new TablaAuditada("devolucionproveedor", "Devoluciones a proveedor", "Almacén"),
            new TablaAuditada("sobrantecampo", "Sobrantes de campo", "Almacén"),
            new TablaAuditada("ajuste_almacen", "Ajustes de inventario", "Almacén"),
            new TablaAuditada("almacenes", "Almacenes", "Almacén"),
            new TablaAuditada("requisicioninsumos", "Requisiciones de insumos", "Almacén"),
            new TablaAuditada("embarques", "Embarques", "Cosecha"),
            new TablaAuditada("cobranza_embarques", "Cobranza de embarques", "Cobranza"),
            new TablaAuditada("maquinaria", "Máquinas", "Maquinaria"),
            new TablaAuditada("maquinaria_mantenimiento", "Mantenimientos", "Maquinaria"),
            new TablaAuditada("maquinaria_lectura", "Lecturas de horómetro u odómetro", "Maquinaria"),
            new TablaAuditada("maquinaria_plan_mtto", "Planes de mantenimiento", "Maquinaria"),
            new TablaAuditada("maquinaria_perfil_mtto", "Perfiles de mantenimiento", "Maquinaria"),
            new TablaAuditada("maquinaria_perfil_detalle", "Servicios de un perfil de mantenimiento", "Maquinaria"),
            new TablaAuditada("catalogo_servicio_mtto", "Catálogo de servicios de mantenimiento", "Maquinaria"),
            new TablaAuditada("bio_analisis_suelo", "Análisis de suelo", "BioBalance"),
            new TablaAuditada("bio_analisis_foliar", "Análisis foliares", "BioBalance"),
            new TablaAuditada("bio_ecp", "Lecturas de extracto de peciolo (ECP)", "BioBalance"),
            new TablaAuditada("cat_protocolos_nutricion", "Plantillas de protocolo", "Protocolos"),
            new TablaAuditada("det_protocolo_aplicaciones", "Eventos de protocolo", "Protocolos"),
            new TablaAuditada("det_protocolo_insumos", "Insumos de eventos de protocolo", "Protocolos"),
            new TablaAuditada("bio_analisis_agua", "Análisis de agua", "BioBalance"),
            new TablaAuditada("bio_monitoreo_crecimiento_cabecera", "Monitoreos de crecimiento", "BioBalance"),
            new TablaAuditada("bio_seguimiento_nutricional", "Seguimientos nutricionales", "BioBalance"),
            new TablaAuditada("usuarios", "Usuarios", "Sistema"));

    /** La tabla del catálogo, o una con su clave técnica como nombre si no está catalogada. */
    public static TablaAuditada de(String clave) {
        for (TablaAuditada t : TODAS) {
            if (t.clave.equals(clave)) {
                return t;
            }
        }
        return new TablaAuditada(clave, clave == null ? "" : clave, "");
    }

    /** Las claves técnicas, en el orden del catálogo. */
    public static List<String> claves() {
        List<String> l = new ArrayList<>();
        for (TablaAuditada t : TODAS) {
            l.add(t.clave);
        }
        return List.copyOf(l);
    }

    /** «Actividades de campo · Eventos»; solo el nombre si el módulo se llama igual («Lotes»). */
    public String nombreConModulo() {
        return modulo.isBlank() || modulo.equals(nombre) ? nombre : nombre + " · " + modulo;
    }

    @Override
    public String toString() {
        return nombre;
    }
}
