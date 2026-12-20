/*
 * Mapa de lotes de SiCRA (escritorio), sobre Leaflet 1.9.4 + markercluster 1.5.3. Mismo dibujo que SiCRA Móvil
 * (app.js: pin por lote, etiqueta fija «lote (ciclo)», agrupación, ventanita con «Ver croquis») más: color por
 * cultivo, capa satelital, ubicar con clic y mover arrastrando (con confirmación en Java).
 *
 * Java → JS: SiCRA.iniciar, satelite, capa, cargar, resaltar, modoUbicar, cancelarUbicar, regresar.
 * JS → Java: java.verCroquis(id), java.ubicar(id, lat, lon), java.mover(id, lat, lon), java.cancelado(),
 *            java.error(texto).
 */
var SiCRA = (function () {
    "use strict";
    var mapa, capaCalles, capaSatelite = null, grupo, marcadores = {}, editable = false;
    var ubicando = null, resaltado = null, antesDeArrastrar = {};

    function avisarError(e) {
        try { if (window.java) java.error(String(e) + (e && e.stack ? " | " + e.stack : "")); } catch (x) { /* sin puente */ }
    }
    window.onerror = function (msg, src, linea) { avisarError(msg + " (" + linea + ")"); };

    function esc(s) {
        return String(s == null ? "" : s).replace(/[&<>"']/g, function (c) {
            return { "&": "&amp;", "<": "&lt;", ">": "&gt;", "\"": "&quot;", "'": "&#39;" }[c];
        });
    }

    function icono(color, destacado) {
        var e = destacado ? 1.3 : 1, w = Math.round(26 * e), h = Math.round(36 * e);
        var borde = destacado ? "#E8A100" : "#FFFFFF", grueso = destacado ? 3 : 2;
        return L.divIcon({
            className: "pinSicra",
            html: '<svg width="' + w + '" height="' + h + '" viewBox="-1 -1 28 38">'
                + '<path d="M13 1C6.4 1 1 6.3 1 12.9 1 22 13 35 13 35s12-13 12-22.1C25 6.3 19.6 1 13 1z" fill="'
                + esc(color) + '" stroke="' + borde + '" stroke-width="' + grueso + '"/>'
                + '<circle cx="13" cy="13" r="4.5" fill="#FFFFFF"/></svg>',
            iconSize: [w, h], iconAnchor: [w / 2, h - 1], popupAnchor: [0, -h + 6], tooltipAnchor: [0, -h + 2]
        });
    }

    function popup(lt) {
        return '<div class="popupLote">'
            + '<p class="popupTit">' + esc(lt.nombre) + '</p>'
            + '<p class="popupMeta"><span class="popupCultivo" style="background:' + esc(lt.color) + '"></span>'
            + esc(lt.cultivo) + '</p>'
            + '<p class="popupMeta">' + esc(lt.ha) + ' Ha · ' + esc(lt.plantas) + ' plantas</p>'
            + (lt.croquis
                ? '<button type="button" class="verCroquis" data-id="' + lt.id + '">Ver croquis</button>'
                : '<p class="popupSin">Sin croquis cargado</p>')
            + '</div>';
    }

    function aviso(texto) {
        var a = document.getElementById("aviso");
        a.textContent = texto || "";
        a.hidden = !texto;
    }

    /*
     * Para conexiones lentas: pedir mosaicos solo al terminar el zoom o el arrastre (no los intermedios, que se
     * cancelan y saturan la red), conservar los de alrededor y reintentar los que fallen.
     */
    var OPCIONES_MOSAICOS = { maxZoom: 19, updateWhenZooming: false, updateWhenIdle: true, keepBuffer: 4 };

    var cuenta = { cargados: 0, errores: 0, abandonados: 0 };

    function conReintentos(capa) {
        capa.on("tileload", function () { cuenta.cargados++; });
        capa.on("tileerror", function (e) {
            cuenta.errores++;
            var n = Number(e.tile.getAttribute("data-intentos") || 0) + 1;
            if (n > 3) { cuenta.abandonados++; return; }        // 3 reintentos: 1.5 s, 3 s, 4.5 s
            e.tile.setAttribute("data-intentos", n);
            setTimeout(function () {
                var u = capa.getTileUrl(e.coords);
                e.tile.src = u + (u.indexOf("?") < 0 ? "?" : "&") + "r=" + n;
            }, 1500 * n);
        });
        return capa;
    }

    function opciones(extra) {
        var o = {}, k;
        for (k in OPCIONES_MOSAICOS) o[k] = OPCIONES_MOSAICOS[k];
        for (k in extra) o[k] = extra[k];
        return o;
    }

    /** @param urlCalles mosaicos de Calles: sicramapa://… (caché en disco de SiCRA) o el de OpenStreetMap. */
    function iniciar(puedeEditar, urlCalles) {
        editable = !!puedeEditar;
        // Sin desvanecido de mosaicos: con WebView, la transición de opacidad también dejaba cuadros sin pintar.
        mapa = L.map("mapa", { zoomControl: true, worldCopyJump: true, fadeAnimation: false });
        capaCalles = conReintentos(L.tileLayer(urlCalles || "https://tile.openstreetmap.org/{z}/{x}/{y}.png",
                opciones({ attribution: "© OpenStreetMap" }))).addTo(mapa);
        // Desde el zoom 17 ya no se agrupa: el lote resaltado (y los cercanos) se ven sueltos.
        grupo = L.markerClusterGroup({ maxClusterRadius: 45, spiderfyOnMaxZoom: true, showCoverageOnHover: false,
            disableClusteringAtZoom: 17 });
        mapa.addLayer(grupo);
        mapa.setView([23.6, -102.5], 5);                 // México, hasta que lleguen los lotes
        mapa.on("click", function (e) {
            if (ubicando === null) return;
            var id = ubicando;
            cancelarUbicar();
            java.ubicar(id, e.latlng.lat, e.latlng.lng);
        });
        mapa.on("popupopen", function (e) {
            var b = e.popup.getElement().querySelector(".verCroquis");
            if (b) b.onclick = function () { java.verCroquis(Number(b.getAttribute("data-id"))); };
        });
        document.addEventListener("keydown", function (e) {
            if ((e.key === "Escape" || e.keyCode === 27) && ubicando !== null) {
                cancelarUbicar();
                java.cancelado();
            }
        });
    }

    /** Capa satelital disponible (url con llave) o null para quitarla. */
    function satelite(url) {
        var activa = capaSatelite && mapa.hasLayer(capaSatelite);
        if (capaSatelite) mapa.removeLayer(capaSatelite);
        capaSatelite = url ? conReintentos(L.tileLayer(url, opciones({
            tileSize: 512, zoomOffset: -1,
            attribution: "Powered by Esri · Esri, Maxar, Earthstar Geographics"
        }))) : null;
        if (activa) capa(capaSatelite ? "SATELITE" : "CALLES");
        return capaSatelite !== null;
    }

    function capa(nombre) {
        if (nombre === "SATELITE" && capaSatelite) {
            if (mapa.hasLayer(capaCalles)) mapa.removeLayer(capaCalles);
            if (!mapa.hasLayer(capaSatelite)) capaSatelite.addTo(mapa);
        } else {
            if (capaSatelite && mapa.hasLayer(capaSatelite)) mapa.removeLayer(capaSatelite);
            if (!mapa.hasLayer(capaCalles)) capaCalles.addTo(mapa);
        }
    }

    function cargar(lotes, encuadrar) {
        grupo.clearLayers();
        marcadores = {};
        resaltado = null;
        var puntos = [];
        lotes.forEach(function (lt) {
            var m = L.marker([lt.lat, lt.lon], { icon: icono(lt.color, false), draggable: editable, title: lt.nombre });
            m.lote = lt;
            m.bindTooltip(esc(lt.etiqueta), { permanent: true, direction: "top", className: "etqLote" });
            m.bindPopup(popup(lt));
            m.on("dragstart", function () { antesDeArrastrar[lt.id] = m.getLatLng(); m.closePopup(); });
            m.on("dragend", function () {
                var p = m.getLatLng();
                java.mover(lt.id, p.lat, p.lng);
            });
            grupo.addLayer(m);
            marcadores[lt.id] = m;
            puntos.push([lt.lat, lt.lon]);
        });
        // Sin animación: un resaltar() inmediato no debe cruzarse con un acercamiento en curso.
        if (encuadrar && puntos.length === 1) mapa.setView(puntos[0], 16, { animate: false });
        else if (encuadrar && puntos.length > 1) mapa.fitBounds(puntos, { padding: [40, 40], maxZoom: 16, animate: false });
        return puntos.length;
    }

    function resaltar(id) {
        var m = marcadores[id];
        if (!m) return false;
        if (resaltado && marcadores[resaltado]) {
            marcadores[resaltado].setIcon(icono(marcadores[resaltado].lote.color, false));
        }
        resaltado = id;
        m.setIcon(icono(m.lote.color, true));
        mapa.setView(m.getLatLng(), Math.max(mapa.getZoom(), 17), { animate: false });
        setTimeout(function () {
            if (grupo.getVisibleParent(m) === m) m.openPopup();
            else grupo.zoomToShowLayer(m, function () { m.openPopup(); });
        }, 250);
        return true;
    }

    function modoUbicar(id, etiqueta) {
        ubicando = id;
        mapa.closePopup();
        document.getElementById("mapa").classList.add("ubicando");
        aviso("Haga clic donde está " + etiqueta + "  ·  Esc para cancelar");
    }

    function cancelarUbicar() {
        ubicando = null;
        document.getElementById("mapa").classList.remove("ubicando");
        aviso("");
    }

    /** Regresa un pin arrastrado a donde estaba (no se confirmó). */
    function regresar(id) {
        var m = marcadores[id], p = antesDeArrastrar[id];
        if (m && p) m.setLatLng(p);
        delete antesDeArrastrar[id];
    }

    /** Prepara (o termina) la captura para PDF: cierra la ventanita y oculta los botones de zoom. */
    function captura(activar) {
        if (activar) mapa.closePopup();
        document.body.classList.toggle("captura", !!activar);
        return true;
    }

    /** Mosaicos del zoom actual que aún no tienen imagen (para esperar antes de capturar). */
    function mosaicosPendientes() {
        var c = document.querySelectorAll(".leaflet-tile-container"), p = 0, i, j, im;
        for (i = 0; i < c.length; i++) {
            if (c[i].style.zIndex !== "" + mapa.getMaxZoom()) continue;
            im = c[i].querySelectorAll("img.leaflet-tile");
            for (j = 0; j < im.length; j++) if (!im[j].classList.contains("leaflet-tile-loaded")) p++;
        }
        return p;
    }

    /** Diagnóstico (pruebas): centro, zoom, pines dibujados y el lote resaltado. */
    function estado() {
        var c = mapa.getCenter(), r = resaltado && marcadores[resaltado];
        return JSON.stringify({
            centro: [c.lat, c.lng], zoom: mapa.getZoom(), resaltado: resaltado,
            loteEn: r ? [r.getLatLng().lat, r.getLatLng().lng] : null,
            visible: r ? grupo.getVisibleParent(r) === r : null,
            pinesDom: document.querySelectorAll(".pinSicra").length,
            mosaicos: cuenta,
            // del zoom actual: cuántos hay en pantalla y cuántos ya tienen imagen
            enZoom: (function () {
                var c = document.querySelectorAll(".leaflet-tile-container"), t = 0, ok = 0, i, j, im;
                for (i = 0; i < c.length; i++) {
                    if (c[i].style.zIndex !== "" + mapa.getMaxZoom()) continue;
                    im = c[i].querySelectorAll("img.leaflet-tile");
                    for (j = 0; j < im.length; j++) { t++; if (im[j].classList.contains("leaflet-tile-loaded")) ok++; }
                }
                return [ok, t];
            })(),
            tam: [mapa.getSize().x, mapa.getSize().y]
        });
    }

    function protegido(f) {
        return function () {
            try { return f.apply(null, arguments); } catch (e) { avisarError(e); return null; }
        };
    }

    return {
        iniciar: protegido(iniciar), satelite: protegido(satelite), capa: protegido(capa), cargar: protegido(cargar),
        resaltar: protegido(resaltar), modoUbicar: protegido(modoUbicar), cancelarUbicar: protegido(cancelarUbicar),
        regresar: protegido(regresar), estado: protegido(estado), captura: protegido(captura),
        mosaicosPendientes: protegido(mosaicosPendientes)
    };
})();
