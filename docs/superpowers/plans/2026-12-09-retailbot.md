# RetailBot Volta — Plan de implementación

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Convertir el proyecto Spring `endpoint` en el chatbot RetailBot de Volta (stock, rastreo, devoluciones) con prompts `.st`, `.entity()`, persistencia JSON, streaming SSE, memoria de conversación y una página web con identidad de marca.

**Architecture:** Un orquestador Java clasifica cada mensaje con `.entity()`, lo manda a un flujo por intención que extrae datos con `.entity()` y aplica las reglas de negocio contra los JSON, y al final genera la respuesta con un `.st` por intención, en streaming y con `MessageChatMemoryAdvisor`. El controlador convierte el `Flux<String>` en eventos SSE (`token`, `card`, `fin`, `error`). Frontend estático sin frameworks.

**Tech Stack:** Spring Boot 4.1.1, Spring AI 2.0.1 (OpenAI starter, ChatMemory, StringTemplate), Java 25, Reactor, Jackson, JUnit 5 + Mockito, HTML/CSS/JS vanilla.

**Spec:** `docs/superpowers/specs/2026-12-09-retailbot-design.md`. Es obligatorio leerlo junto con este plan: las reglas de negocio de §6.5–§6.7 están ahí con detalle.

## Global Constraints

- Cero texto de prompt en código Java. Todo prompt vive en `src/main/resources/prompts/*.st` y se carga como `Resource` con `PromptTemplate` (R2).
- Paquete raíz: `com.example.endpoint`. Subpaquetes: `config`, `controller`, `service`, `service.flow`, `repository`, `model`, `state`.
- Modelo: `gpt-4.1-mini`, temperature `0.7`, max-tokens `500`, presence-penalty `0.4`. Las llamadas de clasificación y extracción usan temperature `0` mediante opciones por llamada.
- Datos de solo lectura en `src/main/resources/data/catalogo.json` y `pedidos.json`. Las devoluciones se escriben en `./data/devoluciones.json`.
- Folio `DEV-` más 3 dígitos. Empieza en `DEV-089`. Propiedad `retailbot.devoluciones.reiniciar-al-arrancar=true` por defecto.
- `diasTranscurridos` se lee del JSON; nunca se calcula a partir de la fecha.
- Plazo de devolución: `diasTranscurridos <= 30` y `estado == "Entregado"`.
- Todo el texto visible para el usuario va en español. El tono lo da `system.st`: juvenil, directo y energético.
- No leer, imprimir ni commitear `.env`.
- Las pruebas no llaman a OpenAI. `ChatClient` se mockea y el perfil de pruebas usa una API key falsa.

## Review Focus

1. **Mayúsculas, minúsculas y acentos** ("sudadera volt", "NEGRO", "única"). Se espera que encuentre el producto igual. Prueba en Task 2: `buscaSinImportarMayusculasNiAcentos`.
2. **Número de pedido escrito de otra forma** ("ped441", "PED 441", "ped-441"). Se espera que lo normalice a `PED-441`. Prueba en Task 2: `normalizaNumeroDePedido`.
3. **Mensaje vacío o solo espacios en el endpoint.** Se espera 400 sin llamar al modelo. Prueba en Task 7: `mensajeVacioDevuelve400`.
4. **Fallo de OpenAI a mitad del stream** (rate limit o error de red). Se espera un evento `error` con un texto amigable y que el stream se cierre sin colgar la UI. Prueba en Task 7: `errorDelModeloEmiteEventoError`.
5. **Dos devoluciones casi simultáneas.** Los folios no se repiten y el archivo no se corrompe. Prueba en Task 3: `foliosConcurrentesSonUnicos`.

---

### Task 0: Repositorio git y limpieza

**Files:**
- Modify: `.gitignore` (agregar `/data/` y `*.log`)
- Delete: `src/main/java/com/example/endpoint/controller/ChatController.java`, `POSTMAN.md`, `app-dev.log`, `app-dev.err.log`

- [ ] **Step 1:** Ejecutar `git init` en `endpoint/`. Antes de cualquier `git add`, confirmar que `.env` está en `.gitignore`.
- [ ] **Step 2:** Borrar los archivos listados arriba. `OpenAiExceptionHandler` se conserva por ahora; en Task 7 se adapta.
- [ ] **Step 3:** En `pom.xml`, poner `<name>` y `<description>` como `retailbot` y "RetailBot Volta". Correr `.\mvnw.cmd -q compile`. Esperado: BUILD SUCCESS.
- [ ] **Step 4:** Commit: `chore: init repo y retirar CRUD de práctica`.

### Task 1: Modelo y datos

**Files:**
- Create: `model/Producto.java`, `model/Pedido.java`, `model/Devolucion.java`, `model/ConsultaProducto.java`, `model/SolicitudDevolucion.java`, `model/Intencion.java`, `model/ClasificacionIntencion.java`
- Create: `src/main/resources/data/catalogo.json`, `src/main/resources/data/pedidos.json`

**Interfaces:**
- Produces:
  - `record Producto(String id, String producto, String talla, String color, int stock, int precio)`
  - `record Pedido(String numero, String cliente, String producto, LocalDate fecha, String estado, int diasTranscurridos)`
  - `record Devolucion(String folio, String numeroPedido, String cliente, String producto, String motivo, LocalDateTime fechaRegistro)`
  - `record ConsultaProducto(String producto, String talla, String color)`
  - `record SolicitudDevolucion(String numeroPedido, String motivo)`
  - `enum Intencion { STOCK, RASTREO, DEVOLUCION, INFO, CHARLA, DESPEDIDA }`
  - `record ClasificacionIntencion(Intencion intencion)`

- [ ] **Step 1:** Crear los JSON. Llevan exactamente estas filas del PDF, y en los JSON las claves van en camelCase (`diasTranscurridos`):
  - P001 Sudadera Volt M Negro stock 5, precio 650
  - P001 Sudadera Volt L Negro stock 0, precio 650
  - P002 Jogger Urban S Gris stock 3, precio 550
  - P003 Cap Volt Única Blanco stock 10, precio 280
  - Extras: P001 Sudadera Volt S Negro stock 2, P004 Sudadera Volt M Blanco stock 3 (precio 650), P002 Jogger Urban M Gris stock 0, P002 Jogger Urban L Gris stock 6. **No** se agrega XL negro, para que L agotada siga ofreciendo M como en el PDF.
  - Pedidos: PED-441 Luis M., Sudadera Volt M, 2025-08-25, Entregado, 15; PED-442 Sara R., Jogger Urban S, 2025-09-01, En camino, 8; PED-443 Diego T., Cap Volt Única, 2025-06-10, Entregado, 45 (para demostrar el plazo vencido)
- [ ] **Step 2:** Crear los records y el enum. Correr `.\mvnw.cmd -q compile`. Esperado: BUILD SUCCESS.
- [ ] **Step 3:** Commit: `feat: modelo y datos de Volta`.

### Task 2: Repositorios de lectura y reglas de stock

**Files:**
- Create: `repository/CatalogoRepository.java`, `repository/PedidoRepository.java`, `service/Texto.java` (normalización), `service/StockService.java`, `model/ResultadoStock.java`
- Test: `src/test/java/com/example/endpoint/service/StockServiceTest.java`, `.../repository/PedidoRepositoryTest.java`

**Interfaces:**
- Produces:
  - `CatalogoRepository`: `List<Producto> todos()`, `List<String> nombresProductos()`. Carga `classpath:data/catalogo.json` en el constructor.
  - `PedidoRepository`: `Optional<Pedido> buscar(String numero)`. Normaliza el número antes de buscar.
  - `Texto.normalizar(String s) -> String`: minúsculas, sin acentos (`Normalizer` NFD + quitar las marcas diacríticas), trim. `Texto.normalizarPedido(String s) -> String`: extrae los dígitos y devuelve `"PED-" + digitos`, o `null`.
  - `sealed interface ResultadoStock` con estos casos:
    - `Disponible(Producto p)`
    - `Agotado(Producto pedido, Producto alternativa)` (la alternativa puede ser null)
    - `OtrosColores(String producto, String talla, List<Producto> opciones)`
    - `NoExiste(String producto, List<String> disponibles)`
    - `FaltanDatos(ConsultaProducto parcial, List<String> faltantes)`
  - `StockService.consultar(ConsultaProducto c) -> ResultadoStock`

- [ ] **Step 1: Escribir las pruebas que deben fallar**
  - `tallaMDisponible`: Sudadera Volt, M, Negro → `Disponible` con stock 5 y precio 650.
  - `tallaLAgotadaOfreceMasCercana`: Sudadera Volt, L, Negro → `Agotado` con alternativa M, stock 5 (como en el ejemplo del PDF).
  - `joggerMAgotadoOfreceL`: Jogger Urban, M, Gris → `Agotado` con alternativa L (S y L están a distancia 1; gana la más grande).
  - `colorInexistenteOfreceOtrosColores`: Sudadera Volt, M, Rojo → `OtrosColores` con M Negro y M Blanco.
  - `productoInexistente`: Playera Zeta → `NoExiste` con la lista de nombres del catálogo.
  - `faltaTalla`: Sudadera Volt, null, Negro → `FaltanDatos` con `["talla"]`.
  - `colorOpcionalSiHayUnSolo`: Cap Volt, Única, null → `Disponible`.
  - `buscaSinImportarMayusculasNiAcentos`: "SUDADERA volt", "m", "negro" → `Disponible`; "cap volt", "unica", "BLANCO" → `Disponible`.
  - `normalizaNumeroDePedido` (en PedidoRepositoryTest): "ped441", "PED 441" y "ped-441" encuentran PED-441; "PED-999" devuelve `Optional.empty()`.

- [ ] **Step 2:** Correr `.\mvnw.cmd -q test -Dtest=StockServiceTest,PedidoRepositoryTest`. Esperado: FAIL (las clases no existen).
- [ ] **Step 3:** Implementar los repositorios, `Texto` y `StockService`. Orden de tallas: `XS, S, M, L, XL, XXL`. "Única" no tiene vecinas. La alternativa es la de menor distancia con stock > 0 del mismo producto y color; en empate, la de índice mayor.
- [ ] **Step 4:** Correr las pruebas. Esperado: PASS.
- [ ] **Step 5:** Commit: `feat: catálogo, pedidos y reglas de stock`.

### Task 3: Devoluciones y persistencia

**Files:**
- Create: `repository/DevolucionRepository.java`, `service/DevolucionService.java`, `model/ResultadoDevolucion.java`
- Modify: `src/main/resources/application.properties` (agregar `retailbot.devoluciones.archivo=./data/devoluciones.json` y `retailbot.devoluciones.reiniciar-al-arrancar=true`)
- Test: `.../repository/DevolucionRepositoryTest.java`, `.../service/DevolucionServiceTest.java`

**Interfaces:**
- Consumes: `PedidoRepository.buscar`, `Pedido`, `Devolucion`.
- Produces:
  - `DevolucionRepository(Path archivo, boolean reiniciar, ObjectMapper om)`: `synchronized Devolucion registrar(Pedido p, String motivo)` (genera el folio, agrega y reescribe el archivo) y `Optional<Devolucion> porPedido(String numero)`.
  - `sealed interface ResultadoDevolucion` con estos casos:
    - `PedidoNoEncontrado(String numero)`
    - `NoEntregado(Pedido p)`
    - `PlazoVencido(Pedido p)`
    - `YaRegistrada(Devolucion d)`
    - `AplicaFaltaMotivo(Pedido p)`
    - `Registrada(Devolucion d, List<String> pasos)`
  - `DevolucionService.evaluar(String numeroPedido, String motivo) -> ResultadoDevolucion`
  - Los pasos son **datos fijos en Java**, no prompt: `"Tienes 5 días para enviar el paquete"`, `"Te llegará la guía de envío a tu correo"`, `"O llévalo a la tienda Volta con tu folio"`.

- [ ] **Step 1: Escribir las pruebas que deben fallar** (con `@TempDir`)
  - `primerFolioEsDev089`: registrar PED-441 → folio `DEV-089`, y el archivo contiene un arreglo con 1 elemento.
  - `folioConsecutivo`: un archivo existente con DEV-090, con `reiniciar=false` → el siguiente es `DEV-091`.
  - `reiniciarVaciaArchivo`: un archivo con un elemento, con `reiniciar=true` → al construir, `porPedido` está vacío y el archivo es `[]`.
  - `foliosConcurrentesSonUnicos`: 20 hilos registran pedidos distintos (Pedido sintético) → 20 folios distintos y el archivo se parsea bien.
  - En DevolucionServiceTest: `ped441SinMotivo` → `AplicaFaltaMotivo`; `ped441ConMotivo` → `Registrada` con folio DEV-089 y 3 pasos; `ped442` → `NoEntregado`; `ped443` → `PlazoVencido`; `ped999` → `PedidoNoEncontrado`; `segundaVez` → `YaRegistrada` con el folio original.
- [ ] **Step 2:** Correr las pruebas. Esperado: FAIL.
- [ ] **Step 3:** Implementar. Crear el directorio padre si no existe. El folio es `String.format("DEV-%03d", max(88, mayorExistente) + 1)`.
- [ ] **Step 4:** Correr las pruebas. Esperado: PASS.
- [ ] **Step 5:** Commit: `feat: devoluciones con folio y persistencia JSON`.

### Task 4: Prompts `.st` y configuración de Spring AI

**Files:**
- Create in `src/main/resources/prompts/`: `system.st`, `clasificacion.st`, `extraer-producto.st`, `extraer-pedido.st`, `stock.st`, `rastreo.st`, `devolucion.st`, `info.st`, `charla.st`, `cierre.st`
- Create: `config/ChatConfig.java`, `config/Prompts.java`
- Modify: `application.properties`
- Create: `src/test/resources/application.properties` (API key falsa: `spring.ai.openai.api-key=test`)
- Test: `.../config/PromptsTest.java`

**Interfaces:**
- Produces:
  - Bean `ChatMemory`: `MessageWindowChatMemory`, `maxMessages(20)`.
  - Bean `ChatClient chatClient`: `defaultSystem(system.st)` y `defaultAdvisors(MessageChatMemoryAdvisor.builder(chatMemory).build())`.
  - Bean `ChatClient extractorClient`: sin system de marca y sin memoria, con opciones por defecto `temperature 0`.
  - `Prompts`: `String render(String nombre, Map<String,Object> vars)`. Carga `classpath:prompts/{nombre}.st`, lo cachea y lo renderiza con `PromptTemplate`.
- Variables de cada `.st`: según la tabla §6.1 del spec. `historial` es texto plano con el formato `usuario: …\nbot: …`.

- [ ] **Step 1:** Escribir `PromptsTest`, que pruebe dos cosas:
  - Que existen los 10 archivos y que `render("stock", Map.of("resultado","X"))` contiene "X".
  - `sinPromptsEnJava`: recorre `src/main/java` y falla si algún `.java` contiene `.system("` o `.user("` con un literal de más de 30 caracteres.
- [ ] **Step 2:** Correr la prueba. Esperado: FAIL.
- [ ] **Step 3:** Escribir los `.st` y `ChatConfig`/`Prompts`.
  - `system.st` incluye la regla dura: no afirmar stock, precios, pedidos ni folios que no aparezcan en los DATOS del mensaje.
  - `clasificacion.st` lista las 6 intenciones con ejemplos cortos en español juvenil.
  - En `application.properties`: modelo `gpt-4.1-mini`, temperature 0.7, max-tokens 500, presence-penalty 0.4. Verificar el prefijo correcto en Spring AI 2.0.1 (`spring.ai.openai.chat.options.*`) arrancando la app y revisando que no haya advertencias de propiedades desconocidas.
- [ ] **Step 4:** Correr la prueba. Esperado: PASS. Correr `EndpointApplicationTests`. Esperado: PASS con la key falsa.
- [ ] **Step 5:** Commit: `feat: prompts .st y configuración de Spring AI`.

### Task 5: Estado de conversación, clasificador y extractores

**Files:**
- Create: `state/Pendiente.java`, `state/ConversationStateStore.java`, `service/IntentClassifier.java`, `service/Extractor.java`, `service/Historial.java`
- Test: `.../state/ConversationStateStoreTest.java`

**Interfaces:**
- Produces:
  - `sealed interface Pendiente` con `Ninguno`, `EsperandoDatosProducto(ConsultaProducto parcial)`, `EsperandoPedidoRastreo`, `EsperandoPedidoDevolucion` y `EsperandoMotivo(String numeroPedido)`.
  - `ConversationStateStore`: `Pendiente get(String cid)` (por defecto `Ninguno`), `void set(String cid, Pendiente p)`, `void limpiar(String cid)`.
  - `Historial.texto(String cid, int n) -> String`: últimas n entradas de `ChatMemory`.
  - `IntentClassifier.clasificar(String cid, String mensaje) -> Intencion`: usa `extractorClient` + `clasificacion.st` + `.entity(ClasificacionIntencion.class)`. Si falla, devuelve `CHARLA`.
  - `Extractor.producto(String cid, String mensaje) -> ConsultaProducto` y `Extractor.pedido(String cid, String mensaje) -> SolicitudDevolucion`. Usan `.entity(...)`.

- [ ] **Step 1:** Escribir `ConversationStateStoreTest`: por defecto devuelve `Ninguno`; `set` y luego `get`; `limpiar` vuelve a `Ninguno`.
- [ ] **Step 2:** Correr la prueba. Esperado: FAIL.
- [ ] **Step 3:** Implementar. El store usa `ConcurrentHashMap`. `IntentClassifier` y `Extractor` no llevan pruebas unitarias propias porque se mockean en Task 6.
- [ ] **Step 4:** Correr la prueba. Esperado: PASS.
- [ ] **Step 5:** Commit: `feat: estado, clasificador y extractores`.

### Task 6: Orquestador y flujos

**Files:**
- Create: `service/RetailBotService.java`, `service/Respuesta.java`, `service/flow/StockFlow.java`, `RastreoFlow.java`, `DevolucionFlow.java`, `InfoFlow.java`, `CharlaFlow.java`, `CierreFlow.java`
- Test: `.../service/RetailBotServiceTest.java`

**Interfaces:**
- Consumes: todo lo de las Tasks 2–5.
- Produces:
  - `record Respuesta(String prompt, Map<String,Object> vars, Object card, boolean cierra)`, que es el plan de respuesta de un flujo.
  - `RetailBotService.preparar(String cid, String mensaje) -> Respuesta`: síncrono; hace la clasificación, el enrutamiento, las reglas y actualiza el estado.
  - `RetailBotService.stream(String cid, Respuesta r) -> Flux<String>`: hace `chatClient.prompt().user(prompts.render(r.prompt(), r.vars())).advisors(a -> a.param(ChatMemory.CONVERSATION_ID, cid)).stream().content()`. Al terminar, si `r.cierra()`, limpia la memoria y el estado de `cid`.
  - Card de devolución: `record CardDevolucion(String tipo /*"devolucion"*/, String folio, String pedido, String producto, String motivo, List<String> pasos)`.
- Enrutamiento: tal como dice el spec §6.6. Con algo pendiente, la intención del flujo pendiente o `CHARLA` completa lo que faltaba; `STOCK`, `RASTREO`, `DEVOLUCION`, `INFO` o `DESPEDIDA` lo cancela. `DESPEDIDA` → `CierreFlow` con `cierra=true`.
- Nota sobre memoria: lo que se guarda como mensaje del usuario es el prompt renderizado. Es aceptable; si se quiere que el historial muestre el mensaje original, se puede incluir al inicio de la plantilla como `Cliente dijo: {mensaje}`.

- [ ] **Step 1: Escribir las pruebas que deben fallar.** Se mockean `IntentClassifier` y `Extractor`; se usan los servicios reales y `DevolucionRepository` en un `@TempDir`.
  - `stockAgotado`: STOCK + (Sudadera Volt, L, Negro) → prompt `stock`, `vars.resultado` es `Agotado`, sin card.
  - `devolucionEnDosTurnos`: DEVOLUCION + (PED-441, null) → prompt `devolucion` con caso `AplicaFaltaMotivo`, y el estado queda `EsperandoMotivo("PED-441")`. Luego CHARLA + "me quedó grande" (el extractor devuelve el motivo) → `Registrada`, card con folio DEV-089 y el estado vuelve a `Ninguno`.
  - `devolucionSinNumero`: DEVOLUCION + (null, null) → estado `EsperandoPedidoDevolucion`. Luego CHARLA + "PED-441" → `AplicaFaltaMotivo`.
  - `plazoVencidoCierraFlujo`: DEVOLUCION + PED-443 → `PlazoVencido`, estado `Ninguno`, `cierra=false`.
  - `cambioDeTemaCancelaPendiente`: con `EsperandoMotivo`, llega STOCK → se atiende stock y el estado vuelve a `Ninguno`.
  - `faltaTallaYLuegoLaDa`: STOCK + (Sudadera Volt, null, Negro) → `EsperandoDatosProducto`. Luego CHARLA + "en M" (el extractor devuelve talla M) → se combina con la consulta parcial → `Disponible`.
  - `despedidaCierra`: DESPEDIDA → prompt `cierre`, `cierra=true`.
- [ ] **Step 2:** Correr las pruebas. Esperado: FAIL.
- [ ] **Step 3:** Implementar los flujos y el orquestador.
- [ ] **Step 4:** Correr las pruebas. Esperado: PASS.
- [ ] **Step 5:** Commit: `feat: orquestador y flujos por intención`.

### Task 7: Controlador SSE y manejo de errores

**Files:**
- Create: `controller/ChatController.java`, `controller/ChatRequest.java`
- Modify: `controller/OpenAiExceptionHandler.java` (los errores de las peticiones que no son de streaming responden JSON `{error}`)
- Test: `.../controller/ChatControllerTest.java`

**Interfaces:**
- Consumes: `RetailBotService.preparar` / `stream`.
- Produces:
  - `POST /api/chat/stream`, `produces=TEXT_EVENT_STREAM_VALUE`, body `ChatRequest(String conversationId, String message)` → `Flux<ServerSentEvent<String>>`. Eventos `token`*, luego `card` (JSON, si la hay), luego `fin` (`{}`, si `cierra`). Ante un error, un único `error` con un mensaje amigable y se completa el stream.
  - `GET /api/chat/stream-texto?conversationId&message` → `Flux<String>` (`text/event-stream`), solo texto.
- `preparar` corre dentro de `Mono.fromCallable(...).subscribeOn(Schedulers.boundedElastic())` y luego `flatMapMany`.
- Para que no se pierdan los espacios dentro de los tokens SSE, el `data` de cada `token` va como JSON string (`"\" hola\""`). El frontend hace `JSON.parse`.

- [ ] **Step 1: Escribir las pruebas que deben fallar.** Usar `WebTestClient` bindeado al controlador, o MockMvc con `asyncDispatch`, con `RetailBotService` mockeado.
  - `streamEmiteTokensCardYFin`: el stream devuelve `["Listo", " folio"]` con card y `cierra=true` → los eventos llegan en orden `token, token, card, fin`.
  - `mensajeVacioDevuelve400`: message `"   "` → 400 y `preparar` nunca se llama.
  - `errorDelModeloEmiteEventoError`: el stream emite `Flux.error(new RuntimeException())` después de un token → `token, error` y el stream se completa.
  - `streamTextoDevuelveSoloTexto`: GET → los cuerpos concatenados son "Listo folio".
- [ ] **Step 2:** Correr las pruebas. Esperado: FAIL.
- [ ] **Step 3:** Implementar.
- [ ] **Step 4:** Correr `.\mvnw.cmd -q test`. Esperado: PASS (toda la suite).
- [ ] **Step 5:** Commit: `feat: endpoint SSE con eventos token/card/fin/error`.

### Task 8: Frontend Volta

**Files:**
- Create: `src/main/resources/static/index.html`, `styles.css`, `app.js`, `img/avatar-volt.svg`

**Interfaces:**
- Consumes: `POST /api/chat/stream` (Task 7).

- [ ] **Step 1:** Maquetar según el spec §6.9:
  - Fondo casi negro, acento `#D4FF00`, títulos en "Anton" o "Bebas Neue" (Google Fonts) y texto en una sans legible.
  - Encabezado con avatar y "Volt · Asistente Volta".
  - Burbujas con avatar, indicador de "escribiendo…" e input con Enter.
  - Mensaje de bienvenida al cargar, generado en el cliente; no se llama al modelo para esto.
  - Responsive: en móvil el chat ocupa toda la pantalla.
- [ ] **Step 2:** `app.js` hace lo siguiente:
  - El `conversationId` sale de `sessionStorage` o se crea con `crypto.randomUUID()`.
  - Hace `fetch` POST y lee `response.body.getReader()` con un parser SSE propio (separa por `\n\n` y lee las líneas `event:` y `data:`).
  - Cada `token` se pasa por `JSON.parse` y se agrega a la burbuja; `card` dibuja la tarjeta (folio grande, pedido, producto, motivo, pasos); `fin` desactiva el input y muestra el botón "Nueva conversación" (nuevo UUID y limpia la pantalla); `error` muestra una burbuja de error y reactiva el input.
  - El texto del bot se inserta con `textContent`, nunca con `innerHTML`.
- [ ] **Step 3:** Verificación manual: con `.env` presente, correr `.\mvnw.cmd spring-boot:run`, abrir `http://localhost:8080` y reproducir la conversación del PDF. Esperado:
  - Se ve que el texto va llegando de a poco.
  - Aparece la tarjeta con DEV-089.
  - Al decir "No, gracias" el input se desactiva.
  - Existe `./data/devoluciones.json` con la devolución.
- [ ] **Step 4:** Commit: `feat: interfaz web de Volta con streaming y tarjeta de folio`.

### Task 9: README

**Files:**
- Create: `README.md`

- [ ] **Step 1:** Escribir lo que pide el spec §6.11: cómo correrlo, la conversación de demo (incluidos PED-442 y PED-443 para mostrar los rechazos), la justificación de temperature, max-tokens y presence-penalty, temperature 0 en la extracción, el cambio de modelo, `reiniciar-al-arrancar`, los dos endpoints de streaming, un diagrama ASCII y una tabla de rubro → archivos.
- [ ] **Step 2:** Correr `.\mvnw.cmd -q test`. Esperado: PASS.
- [ ] **Step 3:** Commit: `docs: README con justificación de configuración`.
