# SiCRA-FX

Núcleo (MVC) e interfaz JavaFX de **SiCRA — Sistema Integral de Control y Registro Agrícola**.

Proyecto de la migración gradual de la interfaz de SiCRA de Swing a JavaFX. El plan completo está en el
repositorio de Pineapple: `docs/PLAN_MIGRACION_JAVAFX.md`.

## Módulos

| Módulo | Paquete | Contenido | Regla |
|---|---|---|---|
| `sicra-core` | `mx.sicra.core` | Modelo, datos (DAO), servicios, infraestructura (BD, credenciales, configuración, Paleta) | **No** importa `javafx.*` ni `javax.swing.*`; se prueba con JUnit 5 |
| `sicra-fx` | `mx.sicra.fx` | Vistas FXML, controladores, componentes, tema y el puente con Swing | Nunca consulta la BD en el hilo de JavaFX |

Paquetes de `sicra-fx`: `base` (ArranqueFX, VentanaFX), `componentes` (GraficaFX…), `tema` (TemaFX), `demo`.

## Requisitos

- **JDK 21 con JavaFX** (desarrollo: BellSoft Liberica 21 *Full*). JavaFX se declara con scope `provided`:
  en ejecución lo aporta el JDK o el JRE generado con jlink.
- Maven: se usa el wrapper incluido (`./mvnw`), no hace falta instalarlo.
- Scene Builder (Gluon) para editar los `.fxml`.

## Comandos

```bash
./mvnw install                      # compila, prueba y deja los JAR en ~/.m2
./mvnw -pl sicra-fx exec:exec       # ejecuta la demostración JavaFX (tras install)
```

En NetBeans: abrir la carpeta como proyecto Maven; "Run" sobre `sicra-fx` ejecuta `mx.sicra.fx.demo.DemoSiCRA`.
`mx.sicra.fx.demo.DemoPuenteSwing` muestra la pantalla JavaFX dentro de una ventana Swing (convivencia con Pineapple).

## Librerías

| Librería | Versión | Licencia | Uso |
|---|---|---|---|
| OpenJFX | 21 | GPL v2 + Classpath Exception | Interfaz |
| AtlantaFX | 2.0.1 | MIT | Tema claro/oscuro |
| Ikonli (+ Material Design 2) | 12.4.0 | Apache 2.0 | Íconos |
| FXGraphics2D | 1.8 | BSD-3 | Dibujar JFreeChart en JavaFX |
| JFreeChart | 1.0.19 | LGPL 2.1 | Gráficas (misma versión que JasperReports 6 de Pineapple) |
| JUnit Jupiter | 5.14.5 | EPL 2.0 | Pruebas |
