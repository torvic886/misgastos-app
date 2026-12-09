# Propuesta de diseño de la interfaz (JavaFX)

> **Estado: propuesta pendiente de aprobación (2026-12-09).** Es solo análisis. No se modificó código, FXML, CSS ni la base de datos. Ninguna mejora se implementa sin visto bueno.
>
> **Cómo leer este documento.** **[C] Comprobado** es un hecho medido en el repositorio, con su evidencia. **[S] Sugerencia** es una propuesta de diseño. **[H] Hipótesis** es algo probable que hay que verificar ejecutando la aplicación.

## 1. Estado actual

### 1.1 Lo que ya está bien

- **[C]** Ya existe un esqueleto de sistema. `.root` declara colores con nombre (`-primary`, `-text-muted`, `-border`…) y la cabecera de [styles.css](../../src/main/resources/css/styles.css) documenta las escalas de espaciado, radios, tipografía y elevación. El CSS usa variables 474 veces.
- **[C]** Las clases siguen mayoritariamente kebab-case: 355 selectores frente a 93 clases únicas raíz.
- **[C]** La navegación lateral está agrupada (GASTOS, PERSONAS, MÁQUINAS, SISTEMA). Tiene estado activo (`active`), modo compacto (`compact`) y menú plegable (`collapsed`), en [DashboardController](../../src/main/java/com/misgastos/controller/DashboardController.java).
- **[C]** Los PDF (comprobante y calendario) ya tienen una identidad sobria en blanco y negro que funciona bien.

### 1.2 Hallazgos comprobados

| ID | Hallazgo | Evidencia |
|---|---|---|
| UI-01 | Los estilos están repartidos fuera del CSS | 296 atributos `style="…"` en los 37 FXML: gestion-usuarios 51, contadores 33, inicio 24, respaldo 22, gestion-maquinas 21, gestion-turnos 20. Además hay 140 `setStyle(` en Java: CalendarioTurnos 19, Inicio 17, Contadores 14, GestionBilleteros 12. |
| UI-02 | La paleta está fragmentada | 138 colores HEX distintos: 72 en el CSS, 30 en FXML y 76 en Java. Solo `styles.css` tiene 248 colores literales junto a sus 474 usos de variables. |
| UI-03 | Los colores de dominio están duplicados en Java | `AZUL`, `VERDE`, `NARANJA` y `MORADO` están definidos igual en [CalendarioTurnosController:77](../../src/main/java/com/misgastos/controller/CalendarioTurnosController.java#L77) y [ModalSemanaController:71](../../src/main/java/com/misgastos/controller/ModalSemanaController.java#L71). |
| UI-04 | La escala tipográfica real no coincide con la documentada | Se usan 20 tamaños distintos (8, 9, 9.5, 10, 11, 11.5, 12, 12.5, 13, 13.5, 14, 15, 16, 17, 18, 20, 22, 24, 26, 32 px). La cabecera del CSS documenta 7. |
| UI-05 | Hay radios y sombras sin control | Se usan 10 radios distintos (0 a 28 px); se documentan 4. Hay 26 `dropshadow` en el CSS y 2 en FXML. |
| UI-06 | El CSS es un solo archivo y depende del orden | Tiene 2.016 líneas. Hay bloques añadidos al final («Pegar al final de tu archivo CSS principal», línea 1907) y un encabezado repetido («BUSCAR Y EDITAR GASTOS», líneas 1337 y 1377). Algunos selectores se redefinen varias veces: `.dialog-pane` ×6, `.gasto-screen .date-picker` ×6, `.top-bar` ×5. |
| UI-07 | Se usan emoji como iconos | ⚠ 19, ✅ 11, 🗑 7, ✏ 7, 📊 6, 📅 4, 💾 3, 🔥 3… También están en la marca («💰 ExpenseFlow») y en «🚪 Cerrar Sesión» ([dashboard.fxml](../../src/main/resources/fxml/dashboard.fxml)). Conviven con flechas de texto ◀ ▶ ▸ ◂. |
| UI-08 | Los diálogos no son uniformes | Hay 83 `new Alert(` en 31 archivos, pero solo 16 lugares añaden la hoja de estilos al `DialogPane`. La mayoría de los avisos usan el aspecto por defecto de JavaFX. La hoja de estilos se aplica en 14 lugares distintos. |
| UI-09 | El teclado se declara poco | Ningún FXML usa `defaultButton="true"` (Enter) ni `cancelButton="true"` (Esc). Hay 3 referencias a aceleradores o mnemónicos, y solo 6 clases manejan `KeyCode.ENTER/ESCAPE` en código. |
| UI-10 | Faltan estados vacíos | Hay 44 `TableView`. Solo 17 `<placeholder>` en FXML y 5 `setPlaceholder` en Java. Unas 22 tablas muestran el texto por defecto de JavaFX o nada. |
| UI-11 | La interfaz se construye en Java | Controladores de gran tamaño: RegistroGasto 1.596 líneas, Contadores 1.272, Clientes 984. El calendario crea 22 nodos con estilos en el código. Eso complica tematizar la aplicación. |
| UI-12 | El contraste es insuficiente en varios colores (WCAG AA exige 4,5:1 para texto normal) | `-text-subtle` #94A3B8 sobre blanco: **2,56:1**. Blanco sobre `-success` #48BB78: **2,43:1**. Sobre `-accent` #3B82F6: **3,68:1**. Sobre `-danger` #EF4444: **3,76:1**. Sobre `-primary` #6F6DD9: **4,32:1**. |
| UI-13 | Hay dos azules de marca que compiten | `-primary` #6F6DD9 (morado) y `-accent` #3B82F6 (azul). El foco de JavaFX usa el azul (`-fx-focus-color`) y la marca usa el morado. |

### 1.3 Hipótesis por verificar

- **[H] UI-14.** Solo 10 controladores usan `Task`, `Platform.runLater` o `CompletableFuture`, y hay 5 indicadores de progreso. Es probable que las consultas largas (informes, importaciones, respaldos) congelen la ventana sin dar señal. Se verifica midiendo con datos sintéticos voluminosos.
- **[H] UI-15.** En Windows, JavaFX puede dibujar los emoji en monocromo, con tamaños o alineaciones distintas según la fuente del sistema. Se verifica con capturas en otro equipo.
- **[H] UI-16.** El panel principal define `prefWidth=1200` y `prefHeight=700`. Falta comprobar cómo se ven 1366×768 (portátil común) y 1920×1080 con escalado del 125 %.

## 2. Dirección artística: tres alternativas

Las tres son viables en JavaFX sin dependencias nuevas. Los colores se pueden cambiar en tiempo de ejecución con *looked-up colors*. Las fuentes se pueden incluir como recurso `.ttf` con licencia OFL, sin librerías.

### A. «Libro mayor» ★ recomendada

**Concepto.** Una herramienta contable de precisión: papel, tinta y una sola tinta de acento. Recuerda un libro de cuentas bien llevado. Es coherente con los PDF en blanco y negro que ya gustaron.

**Personalidad.** Sobria, confiable, exacta. Lo importante son las cifras, no la decoración.

| Token | HEX | Uso | Contraste |
|---|---|---|---|
| Papel (fondo) | #FAFAF7 | Fondo de la aplicación | — |
| Superficie | #FFFFFF | Paneles, tablas, formularios | — |
| Tinta | #1A1D1F | Texto principal | 16,2:1 sobre papel |
| Tinta 2 | #5B6168 | Texto secundario | 6,26:1 |
| Tinta 3 | #7A8088 | Solo placeholder o deshabilitado | 3,98:1 |
| Línea | #E4E2DC | Separadores y bordes | — |
| Línea fuerte | #CFCCC4 | Bordes de campos | — |
| Acento (verde contable) | #0F5F55 | Acción principal, selección, foco | 7,53:1 con blanco |
| Acento suave | #E3EFEC | Fila seleccionada, chips | — |
| Positivo | #1F7A4D | Ingresos, éxito | 5,32:1 |
| Negativo | #B42318 | Gastos, errores, borrar | 6,57:1 |
| Advertencia | #B54708 | Avisos | 5,43:1 |
| Información | #1D4ED8 | Enlaces, datos neutros | — |

- **Tipografía.** Segoe UI, que ya está en Windows. Opcionalmente, Inter incluida como recurso (licencia OFL). Escala de 6 pasos: 11 (pie y etiquetas), 12 (tablas y campos), 13 (cuerpo y botones), 15 (subtítulo), 18 (título de pantalla), 24 (cifra destacada). Pesos 400, 600 y 700, nunca más de dos por pantalla. Cifras alineadas a la derecha.
- **Espaciado.** Base de 4 px: 4, 8, 12, 16, 24, 32.
- **Bordes, radios y sombras.** Radio 4 en campos y botones, 6 en paneles y 0 en tablas. Sin sombras en paneles: la separación se logra con líneas de 1 px. Solo menús emergentes y diálogos llevan una sombra ligera.
- **Iconografía.** Unos 20 iconos lineales de un solo color, dibujados como `SVGPath` o `-fx-shape` en CSS. Toman el color del texto y reemplazan a los emoji.
- **Navegación.** Barra lateral clara (#F3F2EE), solo texto con icono pequeño. La opción activa lleva una barra de 2 px del color de acento y texto en negrita. El nombre de la pantalla y una ruta corta (por ejemplo, Turnos › Calendario) van en la parte superior.
- **Tablas y formularios.**
  - Tablas: filas de 32 px, línea fina entre filas, sin franjas alternas. Encabezado en mayúsculas pequeñas de 11 px. Números a la derecha. La fila seleccionada usa el acento suave.
  - Formularios: la etiqueta va encima, en 12 px y 600. Campos de 34 px. El error se escribe en texto debajo del campo, además del borde rojo.
- **Ventajas.**
  - Identidad propia: no parece la típica plantilla SaaS morada.
  - Muy legible con muchos datos.
  - Contraste AA en todos los textos.
  - Pantalla y PDF quedan coherentes.
  - Es la más simple de implementar porque elimina sombras y degradados.
- **Desventajas.**
  - Cambia la sensación actual (menú oscuro y morado), así que el usuario necesita adaptarse.
  - Bien hecha es elegante, pero mal aplicada se ve plana.
- **Viabilidad en JavaFX.** Alta. Todo es CSS estándar de JavaFX.

### B. «Grafito»

**Concepto.** Una consola de operaciones: barra lateral grafito muy oscura y contenido claro y preciso. Mantiene continuidad con la marca actual.

**Personalidad.** Técnica, rápida, moderna.

- **Paleta.**

  | Token | HEX |
  |---|---|
  | Lateral | #16181D |
  | Texto lateral | #E6E8EE (14,5:1) |
  | Fondo | #F7F8FA |
  | Superficie | #FFFFFF |
  | Tinta | #17191E |
  | Secundario | #5E6472 |
  | Línea | #E3E5EA |
  | Acento índigo | #4F4CC9 (blanco sobre acento 6,54:1; es la versión accesible del morado actual) |
  | Positivo | #15803D |
  | Negativo | #C2410C / #B91C1C |
  | Advertencia | #A16207 |

- **Tipografía.** Segoe UI o Inter, con la misma escala de 6 pasos.
- **Espaciado.** Base de 4 px.
- **Radios y sombras.** Radio 6 y una sola elevación en diálogos.
- **Iconografía.** Lineal de 1,5 px.
- **Navegación.** Lateral oscura con grupos. Atajos visibles (Ctrl+1…9) y un buscador de pantallas (Ctrl+K) que no necesita librerías.
- **Tablas y formularios.** Densos, con bordes finos y foco índigo visible.
- **Ventajas.**
  - Es la menor ruptura para el usuario actual.
  - Facilita el tema oscuro.
  - Se siente actual.
- **Desventajas.**
  - Es la estética más frecuente en productos SaaS y en interfaces generadas, así que tiene menos identidad.
  - La lateral oscura cansa en jornadas largas.
- **Viabilidad.** Alta.

### C. «Sala de recaudo»

**Concepto.** La identidad del negocio: noche, latón y orden. Hace un guiño discreto al mundo de las máquinas y el recaudo, sin caer en lo temático.

**Personalidad.** Cálida, exclusiva, con carácter.

- **Paleta.**

  | Token | HEX |
  |---|---|
  | Lateral | #0E1A2B (marino nocturno) |
  | Texto lateral | #F2EBDD (14,7:1) |
  | Fondo | #F6F3EC |
  | Superficie | #FFFFFF |
  | Tinta | #1B2230 |
  | Latón | #D4A644 (marino sobre latón 7,77:1) |
  | Latón oscuro para texto | #8A6516 (5,31:1) |
  | Positivo | #2F6B3F |
  | Negativo | #A1262A |

- **Tipografía.** Segoe UI y una tipografía con serifas solo para títulos (por ejemplo Source Serif, OFL, incluida como recurso).
- **Espaciado.** Base de 4 px.
- **Radios y sombras.** Radio 2 a 4, líneas finas de latón para separar y sin sombras.
- **Iconografía.** Lineal fina.
- **Navegación.** Lateral marino con la opción activa en latón.
- **Tablas y formularios.** Encabezados en versalitas y filas sobrias.
- **Ventajas.**
  - Es la más memorable y la más propia del negocio.
- **Desventajas.**
  - El latón sobre blanco no sirve para texto (3,16:1), lo que obliga a reglas estrictas.
  - Corre el riesgo de parecer ostentosa.
  - Se imprime peor.
  - Introduce una segunda familia tipográfica.
- **Viabilidad.** Media-alta. Es la que exige más disciplina.

> **Actualización 2026-12-09:** el propietario aprobó e implementó la dirección «Enterprise Hybrid». Es una variante de B con menú medianoche y marca índigo. Ver [DEC-023](10_DECISIONES.md). Los tokens viven en `css/tokens.css`. Esta sección queda como registro del análisis.

### Selección: A «Libro mayor»

ExpenseFlow es una herramienta de **datos densos**: gastos, contadores, nómina, turnos y billeteros. Se usa muchas horas y produce documentos impresos en blanco y negro. La alternativa A es la que mejor encaja por varias razones:

1. Lleva la legibilidad y la exactitud de las cifras al primer plano.
2. Corrige todos los contrastes de UI-12.
3. Elimina las sombras y los degradados que hoy se usan sin control (UI-05).
4. Unifica la pantalla con los PDF que ya se aprobaron.
5. Su identidad viene de la disciplina, no de adornos, y eso la aleja de la estética genérica.

Si se quiere más continuidad, se puede tomar de B la lateral oscura como **variante** del tema A. Los tokens lo permiten sin rehacer nada.

## 3. Calidad visual y experiencia

| Aspecto | Hoy | Propuesta |
|---|---|---|
| Jerarquía | 20 tamaños de letra y énfasis por color | **[S]** 6 tamaños y énfasis por peso. Un título por pantalla y una acción principal por vista. |
| Espacio y densidad | Tarjetas con sombra y relleno amplio | **[S]** Paneles planos separados por líneas. Tablas de 32 px y un modo compacto que ya existe (`compact`). |
| Navegación | 18 entradas en 4 grupos | **[S]** Ruta superior, Ctrl+1…9 para los módulos principales y la última pantalla recordada. |
| Accesibilidad | 5 colores por debajo de AA (UI-12) | **[S]** Todos los textos ≥ 4,5:1, foco visible de 2 px y estado que no dependa solo del color (icono o texto). |
| Teclado | Enter y Esc sin declarar (UI-09) | **[S]** `defaultButton` y `cancelButton` en todos los modales, Ctrl+S para guardar y Supr para borrar con confirmación. |
| Consistencia | 83 avisos con aspecto mixto (UI-08) | **[S]** Una sola utilidad de diálogos con estilo, iconos y textos estándar. |
| Resoluciones | Tamaños fijos (UI-16) | **[S]** Mínimo útil 1280×720, con columnas que se ajustan y paneles con desplazamiento. |
| Retroalimentación | Alertas modales incluso para éxitos | **[S]** Aviso breve no bloqueante para éxitos. Los modales quedan para confirmaciones y errores. |
| Estados | ~22 tablas sin estado vacío (UI-10) | **[S]** Un componente de estado vacío con mensaje y acción, un indicador de carga y errores con texto accionable. |
| Rendimiento | Posible bloqueo de la interfaz (UI-14) | **[S]** Tareas largas en segundo plano (`Task`) con indicador, después de verificar UI-14. |

## 4. Design system

### 4.1 Tokens (looked-up colors de JavaFX)

JavaFX solo permite variables para **colores**. Las medidas (tamaños, radios, espaciado) se resuelven con **clases semánticas**, no con valores sueltos.

```css
/* tokens.css – tema claro (A «Libro mayor») */
.root {
  -ef-papel: #FAFAF7;   -ef-superficie: #FFFFFF;  -ef-lateral: #F3F2EE;
  -ef-tinta: #1A1D1F;   -ef-tinta-2: #5B6168;     -ef-tinta-3: #7A8088;
  -ef-linea: #E4E2DC;   -ef-linea-fuerte: #CFCCC4;
  -ef-acento: #0F5F55;  -ef-acento-hover: #0B4A42; -ef-acento-suave: #E3EFEC;
  -ef-positivo: #1F7A4D; -ef-negativo: #B42318; -ef-advertencia: #B54708; -ef-info: #1D4ED8;
  -ef-turno-1: #1D3FA8; -ef-turno-2: #0B6B5C; -ef-turno-medio: #8A4B08;   /* dominio */
  -fx-accent: -ef-acento; -fx-focus-color: -ef-acento;
  -fx-base: -ef-superficie; -fx-background: -ef-papel;
}
/* tema-oscuro.css – solo redefine tokens */
.root.tema-oscuro { -ef-papel: #121417; -ef-superficie: #1A1D21; -ef-tinta: #ECEDEE; … }
```

Los nombres llevan el prefijo `-ef-` y son **semánticos**: dicen el uso, no el color. Los colores de dominio, como los de los turnos, también son tokens. Así se eliminan las constantes de UI-03.

### 4.2 Organización de archivos

```
css/
  tokens.css            colores (tema claro)
  tema-oscuro.css       solo redefine tokens
  base.css              tipografía, controles JavaFX (text-field, combo, table-view, scroll)
  componentes/
    botones.css  campos.css  tablas.css  dialogos.css  navegacion.css
    estados.css  (vacío, carga, error, éxito)   chips.css   calendario.css
  pantallas/            solo excepciones justificadas, una por módulo
```

Un único punto de carga, por ejemplo `Estilos.aplicar(Scene)` y `Estilos.aplicar(DialogPane)`, reemplaza los 14 lugares que hoy agregan la hoja (UI-08). Cambiar de tema consiste en añadir o quitar `tema-oscuro` en `.root`.

### 4.3 Componentes y convención de nombres

**Convención.** Las clases siguen `componente`, `componente-variante` y estados con `is-…`, en kebab-case y en español donde ya hay costumbre.

| Componente | Clases | Estados |
|---|---|---|
| Botón | `btn`, `btn-primario`, `btn-secundario`, `btn-peligro`, `btn-texto`, `btn-icono` | `:hover`, `:pressed`, `:focused`, `:disabled` |
| Campo | `campo`, `campo-etiqueta`, `campo-ayuda`, `campo-error` | `:focused`, `:invalid` (PseudoClass propia), `:disabled` |
| Tabla | `tabla`, `tabla-densa`, `col-numero`, `col-acciones` | `:selected`, `:hover`, `:empty` |
| Navegación | `nav`, `nav-grupo`, `nav-item`, `nav-item-icono` | `is-activo`, `is-plegado` |
| Diálogo | `dialogo`, `dialogo-confirmar`, `dialogo-peligro` | — |
| Chip o estado | `chip`, `chip-positivo`, `chip-negativo`, `chip-advertencia`, `chip-neutro` | — |
| Estado de vista | `estado-vacio`, `estado-carga`, `estado-error` | — |
| Tipografía | `t-titulo`, `t-subtitulo`, `t-cuerpo`, `t-etiqueta`, `t-pie`, `t-cifra` | — |
| Icono | `icono` + `icono-borrar`, `icono-editar`… (`-fx-shape`) | hereda el color del texto |

### 4.4 Reglas

1. En FXML no hay `style="…"`, solo `styleClass`. En Java no hay `setStyle` con colores; se usa `getStyleClass()`.
2. En el CSS no hay HEX fuera de `tokens.css` ni de `tema-oscuro.css`.
3. Solo existen los tamaños de las clases `t-*`. Radios: 0, 4 y 6. Hay una sola sombra y es para diálogos y menús.
4. El estado no se comunica solo con color.

### 4.5 Migración futura a Angular

Los tokens `-ef-*` se traducen uno a uno a propiedades CSS `--ef-*`. Los componentes de la tabla 4.3 se corresponden con componentes Angular (`ef-btn`, `ef-tabla`, `ef-estado-vacio`). Conviene mantener la lista de tokens como tabla neutral en este documento, que sirve de fuente para ambos.

## 5. Plan de mejoramiento

| # | Módulo | Archivo afectado | Problema | Evidencia | Mejora | Impacto visual | Impacto en usabilidad | Complejidad | Riesgo | Prioridad |
|---|---|---|---|---|---|---|---|---|---|---|
| 1 | Global | `styles.css` | Contraste insuficiente | UI-12 | Ajustar 5 tokens a AA | Medio | Alto | Baja | Bajo | **Alta** ✅ hecho 2026-12-09 (tokens y degradados con texto blanco) |
| 2 | Global | `styles.css` → `css/*` | CSS monolítico y redefiniciones | UI-06 | Dividir sin cambiar el aspecto (tokens, base, componentes) | Nulo | — | Media | Medio | **Alta** |
| 3 | Global | 31 clases con `Alert` | Diálogos inconsistentes | UI-08 | Utilidad única de diálogos con estilo | Alto | Alto | Media | Bajo | **Alta** ✅ hecho 2026-12-09 (`EstilosVentanas` global, reglas `.dialog-pane` unificadas) |
| 4 | Modales | `modal-*.fxml` (11) | Sin Enter ni Esc | UI-09 | `defaultButton` y `cancelButton` | Nulo | Alto | Baja | Bajo | **Alta** ✅ hecho 2026-12-09 (Esc en las 11; Enter en 9: no en semana ni en máquina) |
| 5 | Tablas | 22 tablas | Sin estado vacío | UI-10 | `<placeholder>` estándar | Medio | Medio | Baja | Bajo | **Alta** ✅ hecho 2026-12-09 (quedaban 3 en FXML: usuarios, lista y registro de gastos) |
| 6 | Navegación y acciones | `dashboard.fxml` y otros | Emoji como iconos | UI-07 | Iconos `-fx-shape` | Alto | Medio | Media ✅ en parte 2026-12-09 (25 iconos CSS en menú, login, inicio, respaldo, usuarios, reportes y botones Editar/Eliminar; quedan textos de informes y categorías guardadas, que el código o los datos usan) | Bajo | Media |
| 7 | Usuarios, Contadores, Inicio, Respaldo, Máquinas, Turnos | FXML con más `style=` | Estilos en línea | UI-01 | Pasar a clases, un módulo por entrega | Medio | — | Media ✅ hecho 2026-12-09 en Usuarios, Contadores, Inicio, Respaldo, Máquinas, Turnos, Calendario y Reparto (clases por pantalla bajo `.pantalla-*`; comparación píxel a píxel sin diferencias). Quedan los `style=` menores de otras pantallas y los `setStyle` en Java | Medio | Media |
| 8 | Turnos | `CalendarioTurnosController`, `ModalSemanaController` | Colores duplicados en Java | UI-03 | Clases `turno-1/2/medio` con tokens | Bajo | — | Baja | Bajo | Media ✅ hecho 2026-12-09 (`ColoresTurno` + colores con nombre en styles.css) |
| 9 | Global | CSS, FXML y Java | Escala tipográfica y radios dispersos | UI-04, UI-05 | Clases `t-*` y 3 radios | Alto | Medio | Media | Medio | Media |
| 10 | Informes, Respaldo, Importar | Controladores | Posible bloqueo de la interfaz | UI-14 [H] | Verificar y pasar a `Task` con indicador | Bajo | Alto | Media | Medio | Media |
| 11 | Global | Nuevo `tokens.css` | Sin dirección visual propia | §2 | Aplicar «Libro mayor» | Muy alto | Alto | Alta | Medio | Media-larga |
| 12 | Global | `tema-oscuro.css` | Sin tema oscuro | — [S] | Redefinir tokens | Alto | Medio | Media | Bajo | Baja |
| 13 | Gastos, Contadores, Clientes | Controladores de más de 900 líneas | Interfaz construida en Java | UI-11 | Extraer componentes al tocar cada pantalla | Bajo | — | Alta | Alto | Baja |

### Plazos

- **Corto plazo (sin cambio visible o con mejoras puntuales):**
  - 1: contraste.
  - 4: Enter y Esc.
  - 5: estados vacíos.
  - 3: diálogos.
  - 2: dividir el CSS **sin cambiar el aspecto**.
- **Mediano plazo:**
  - 6: iconos.
  - 8: colores de turnos.
  - 7: estilos en línea, módulo por módulo.
  - 9: escala tipográfica.
  - 10: verificar y corregir bloqueos.
- **Largo plazo:**
  - 11: dirección «Libro mayor» completa.
  - 12: tema oscuro.
  - 13: extraer componentes.

### Implementación incremental sin regresiones

1. **Línea base.** Capturas manuales de cada pantalla con datos sintéticos, para comparar antes y después.
2. **Una entrega por paso y por módulo.** No se cambian `fx:id`, `onAction`, controladores ni servicios: solo `styleClass`, CSS y atributos de teclado. La lógica queda intacta.
3. **Primero la estructura, luego el aspecto.** Se separa el CSS y se centraliza la carga con el mismo aspecto (paso 2). Después se cambian los tokens, lo que afecta a toda la aplicación desde un solo lugar.
4. **Verificación en cada entrega.** Se ejecuta la suite de pruebas, se comparan las capturas y se recorren a mano el login, la navegación y un flujo por módulo.
5. **Reversión simple.** Cada paso es un commit propio. Volver al aspecto anterior equivale a revertir `tokens.css`.

## 6. Límites de este análisis

- La revisión fue **estática**: código, FXML, CSS y la captura del calendario que entregó el usuario. No se ejecutó la aplicación, para no tocar la base real. UI-14 a UI-16 quedan como hipótesis.
- Los conteos se obtuvieron con búsquedas en el repositorio el 2026-12-09. Son aproximados donde se indica (UI-10).
- Las paletas son propuestas. Sus contrastes se calcularon con la fórmula WCAG 2.1.
