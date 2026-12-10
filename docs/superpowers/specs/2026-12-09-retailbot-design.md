# RetailBot Volta — Documento de diseño

Fecha: 2026-12-09 · Proyecto 03 de Sistemas Inteligentes (UAdeO) · Base: proyecto Spring en `endpoint/`

## 1. Intención

Volta es una tienda de ropa urbana para jóvenes de 16 a 30 años que vende en línea y en tienda física. Quiere un chatbot que:

- **nunca confirme disponibilidad sin revisar el stock real** en `catalogo.json`;
- rastree pedidos en `pedidos.json`;
- registre devoluciones solo después de comprobar que el pedido existe y que está dentro de los 30 días;
- hable con un tono juvenil, directo y energético.

Es un proyecto que se califica con la rúbrica del PDF (R1–R5 + exposición = 100 pts; bonus RAG +15). El diseño busca cubrir cada rubro de forma visible y fácil de explicar en clase.

## 2. Metas, no-metas y anti-metas

**Metas**
- Cubrir R1–R5 completos.
- Que la arquitectura permita agregar el bonus RAG (PGVector + QuestionAnswerAdvisor) al final sin rehacer nada.
- Que cada regla de negocio (stock, talla más cercana, plazo de 30 días, folio) viva en Java y se pueda probar sin llamar al modelo.

**No-metas**
- Autenticación o usuarios.
- Avisos reales cuando se reabastece una talla. El bot puede decir "te avisamos", pero no se guarda nada.
- Base de datos para el catálogo o los pedidos: son JSON de solo lectura.
- Implementar el RAG en esta fase.

**Anti-metas** (cosas que harían fallar el proyecto aunque "funcione")
- Que el modelo invente stock, precios, pedidos o folios.
- Prompts escritos dentro del código Java (R2 exige cero).
- Que la respuesta aparezca de golpe en lugar de ir llegando (R4).
- Que el bot registre una devolución fuera de plazo o de un pedido inexistente.

## 3. Restricciones

- Stack existente: Spring Boot 4.1.1, Spring AI 2.0.1, Java 25, `spring-boot-starter-webmvc`, `spring-ai-starter-model-openai`. La API key se lee de `.env` mediante el cargador que ya existe en `EndpointApplication`.
- **Cambio de modelo:** hoy está configurado `gpt-5-mini`, un modelo de razonamiento que solo acepta `temperature = 1` y no admite `presence-penalty`. El PDF pide 0.7 / 500 / 0.4, así que se cambia a **`gpt-4.1-mini`**.
- Los datos van en `src/main/resources/data/`. Los prompts van en `src/main/resources/prompts/*.st`.
- Los recursos del classpath no se pueden modificar en tiempo de ejecución, así que `devoluciones.json` se escribe en disco (ver §6.4).

## 4. Enfoques considerados

| Enfoque | Cómo funciona | A favor | En contra |
|---|---|---|---|
| **A. Clasificar y que Java decida (elegido)** | Una llamada clasifica la intención con `.entity()`. Java la manda a un flujo, que extrae datos con `.entity()`, consulta los JSON y luego genera la respuesta en streaming con un `.st` por intención. | Coincide uno a uno con R2/R3. Los datos nunca los inventa el modelo. Es fácil de explicar y de probar. | Hace 2–3 llamadas al modelo por mensaje. |
| B. Tool calling | Métodos `@Tool` que el modelo decide cuándo llamar. | Hay menos código para enrutar. | No garantiza que revise antes de responder. `.entity()` y la clasificación quedan forzados. |
| C. Mezcla | Clasificación y después tools dentro de cada flujo. | — | Más complejo y no da puntos extra. |

El usuario eligió **A**.

## 5. Arquitectura

```
navegador (index.html + app.js)
   │  POST /api/chat/stream  {conversationId, message}   ← fetch + lectura del stream SSE
   ▼
ChatController  ──►  RetailBotService (orquestador)
                         │ 1. ¿hay estado pendiente? (ConversationStateStore)
                         │ 2. si no: IntentClassifier  → .entity(ClasificacionIntencion)
                         │ 3. flujo según intención:
                         │      StockFlow       → .entity(ConsultaProducto)  + CatalogoRepository
                         │      RastreoFlow     → .entity(SolicitudDevolucion*) + PedidoRepository
                         │      DevolucionFlow  → .entity(SolicitudDevolucion) + PedidoRepository + DevolucionRepository
                         │      CharlaFlow / InfoFlow / CierreFlow
                         │ 4. respuesta final: ChatClient con MessageChatMemoryAdvisor, .stream()
                         ▼
                 Flux<ServerSentEvent>: token… [card] [fin]
```

\* El rastreo reutiliza un record `NumeroPedido` (o `SolicitudDevolucion` sin motivo); el nombre exacto se deja a quien construya.

Todo va en el paquete `com.example.endpoint`, con subpaquetes `config`, `controller`, `service` (orquestador + flujos), `repository`, `model` y `state`.

El `ChatController` actual (CRUD de mensajes de práctica) y `POSTMAN.md` **se eliminan**. Ya existe una copia en `endpoint.zip`. `OpenAiExceptionHandler` se conserva.

## 6. Componentes

### 6.1 Prompts (`resources/prompts/`)

| Archivo | Uso | Variables |
|---|---|---|
| `system.st` | Personalidad Volta: tono juvenil, directo, energético, emojis con moderación, español mexicano. Regla dura: nunca afirmar stock, pedidos ni folios que no vengan en los datos del prompt. | — |
| `clasificacion.st` | Clasifica el último mensaje en `STOCK, RASTREO, DEVOLUCION, INFO, CHARLA, DESPEDIDA`. | `historial`, `mensaje` |
| `extraer-producto.st` | Instrucciones para `.entity(ConsultaProducto)`. | `historial`, `mensaje`, `productos` (nombres válidos del catálogo) |
| `extraer-pedido.st` | Instrucciones para `.entity(SolicitudDevolucion)`. | `historial`, `mensaje` |
| `stock.st` | Redacta la respuesta de disponibilidad con el resultado de Java. | `resultado` (disponible / agotado + alternativa / no existe / faltan datos) |
| `rastreo.st` | Estado del pedido. | `pedido` o `noEncontrado` |
| `devolucion.st` | Cuatro casos: pedir número, pedir motivo, no aplica (motivo), registrada (folio + pasos). | `caso`, datos |
| `info.st` | Preguntas generales (envíos, horarios…). Sin RAG, el bot dice que no tiene ese dato confirmado. Aquí se conectará el RAG. | `mensaje` |
| `charla.st` | Saludo o plática, y redirige a lo que el bot puede hacer. | — |
| `cierre.st` | Despedida limpia (puede mencionar "te avisamos cuando llegue la L" si quedó pendiente en el historial). | — |

Los `.st` se cargan como `Resource` con `@Value("classpath:prompts/…")` y se renderizan con `PromptTemplate`. En Java no queda ningún texto de prompt.

### 6.2 Llamadas al modelo: cuáles usan memoria

- **Clasificación y extracción** (`.entity()`) son llamadas **sin memoria**. Reciben en la plantilla las últimas ~6 entradas del historial (leídas de `ChatMemory`) y usan **temperature 0** con opciones por llamada. Así no ensucian la memoria y salen deterministas.
- **La respuesta final** usa `MessageChatMemoryAdvisor` con `ChatMemory.CONVERSATION_ID = conversationId` y `.stream().content()`. Solo esta llamada guarda el intercambio usuario/bot en la memoria.
- `ChatMemory`: `MessageWindowChatMemory` con `InMemoryChatMemoryRepository`, ventana de 20 mensajes.

### 6.3 Records (`model`)

- `ClasificacionIntencion(Intencion intencion)`, con el enum `Intencion`.
- `ConsultaProducto(String producto, String talla, String color)`. Los campos pueden venir nulos si el usuario no los dijo.
- `SolicitudDevolucion(String numeroPedido, String motivo)`.
- `Producto(id, producto, talla, color, stock, precio)`.
- `Pedido(numero, cliente, producto, fecha, estado, diasTranscurridos)`.
- `Devolucion(folio, numeroPedido, cliente, producto, motivo, fechaRegistro)`.

### 6.4 Datos y repositorios

- `catalogo.json` y `pedidos.json` en `resources/data/`, con exactamente las filas del PDF (P001 M/L, P002, P003; PED-441, PED-442). Se pueden agregar unas cuantas filas más para que la demo tenga variedad (por ejemplo, Sudadera Volt S y XL en negro, otra talla de Jogger), siempre que la fila "Sudadera Volt L Negro stock 0" se quede igual para reproducir el ejemplo.
- `CatalogoRepository` y `PedidoRepository` leen los JSON al arrancar con Jackson.
- `DevolucionRepository` escribe en **`./data/devoluciones.json`** (relativo al directorio de trabajo). Si no existe, lo crea vacío (`[]`). Escribe con un método `synchronized` y reescribe el archivo completo.
- **Folio:** `DEV-` + consecutivo de 3 dígitos. Empieza en 089 para que coincida con el ejemplo del PDF y continúa a partir del mayor folio guardado.
- **Reinicio para la demo (decisión propia):** con la propiedad `retailbot.devoluciones.reiniciar-al-arrancar=true`, que es el valor por defecto, el archivo se vacía al arrancar la app. Así el ejemplo del PDF (PED-441 → DEV-089) se puede repetir en cada ensayo. Mientras la app está corriendo, la persistencia es real: el archivo se puede abrir y ver la devolución, y si se pide otra devolución del mismo pedido se rechaza. Con `false`, los datos se conservan entre reinicios. El README lo explica.
- `diasTranscurridos` se toma **tal cual del JSON**, sin calcularlo desde la fecha. Así la demo no depende del día en que se presente.

### 6.5 Reglas de negocio (Java, con pruebas unitarias)

**Stock**
- Coincidencia sin distinguir mayúsculas ni acentos para producto, talla y color.
- Si falta producto o talla → caso "faltan datos" (el bot los pregunta). El color es opcional si el producto tiene uno solo.
- Si `stock > 0` → disponible, con precio.
- Si `stock = 0` → busca la **talla más cercana** del mismo producto y color con stock > 0. Orden de tallas: XS, S, M, L, XL, XXL. Gana la menor distancia; en empate, la talla más grande. "Única" no tiene alternativa.
- Si no hay ninguna talla de ese color, ofrece otros colores del mismo producto con stock.
- Si el producto no existe → lo dice y menciona lo que sí hay.

**Devolución**
- El pedido no existe → no aplica: "no encontré ese pedido". Se cierra el flujo.
- `estado ≠ Entregado` (por ejemplo PED-442 "En camino") → no aplica, porque aún no lo ha recibido. Se cierra el flujo.
- `diasTranscurridos > 30` → no aplica por plazo vencido. Se cierra el flujo.
- Ya existe una devolución de ese pedido → no aplica y se muestra el folio existente.
- Si aplica y no hay motivo → estado `ESPERANDO_MOTIVO(numeroPedido)`.
- Si aplica y hay motivo → registra, genera folio y da los pasos: 5 días para enviar el paquete, con la etiqueta que llegará por correo, o entregarlo en la tienda física con el folio.

### 6.6 Estado de conversación (`state`)

`ConversationStateStore`: un mapa `conversationId → Pendiente`. `Pendiente` es una sealed interface con estos casos (decisión propia):

- `Ninguno`
- `EsperandoDatosProducto(ConsultaProducto parcial)`: falta talla, producto o color.
- `EsperandoPedidoRastreo`: quiere rastrear, pero no dio el número.
- `EsperandoPedidoDevolucion`: quiere devolver, pero no dio el número.
- `EsperandoMotivo(numeroPedido)`

**Cómo se enruta un mensaje cuando hay algo pendiente:** el orquestador **sigue clasificando**, para que el usuario pueda cambiar de tema.

- Si la intención es la del flujo pendiente, o es `CHARLA` (respuestas cortas como "en L", "PED-441", "me quedó grande"), el mensaje completa lo que faltaba. Para los datos de producto se combina con la consulta parcial.
- Si es otra intención de negocio (`STOCK`, `RASTREO`, `DEVOLUCION`, `INFO`) o `DESPEDIDA`, lo pendiente se cancela y se atiende lo nuevo.

"Sí, avísame cuando llegue" no deja nada pendiente (es una no-meta): el bot solo lo confirma con buena onda. No existe un estado `CERRADA`, porque al cerrar la sesión se borra el estado.

### 6.7 Cierre de sesión

- La sesión se cierra cuando la intención es `DESPEDIDA` (por ejemplo, "no, gracias" después de "¿algo más?").
- Después de registrar una devolución o de un "no aplica", el flujo de devolución termina y el bot pregunta "¿Algo más?" sin cerrar la sesión. Así se cumple la nota del PDF: "cierra el flujo al registrar una devolución o al confirmar que no hay acción pendiente".
- Al cerrar: se responde con `cierre.st` en streaming y se envía el evento `fin`. El servidor borra la memoria y el estado de ese `conversationId`. La página desactiva el input y muestra el botón "Nueva conversación", que genera un `conversationId` nuevo.

### 6.8 API

**`POST /api/chat/stream`** (`produces = text/event-stream`)

Body: `{ "conversationId": "uuid", "message": "..." }`

Devuelve `Flux<ServerSentEvent<String>>` con estos eventos:

| event | data | Cuándo |
|---|---|---|
| `token` | fragmento de texto | Mientras el modelo responde. |
| `card` | JSON `{tipo:"devolucion", folio, pedido, producto, motivo, pasos:[…]}` | Al registrar una devolución. Opcionalmente `{tipo:"stock", producto, talla, color, precio, disponible}` cuando se confirma disponibilidad. |
| `fin` | `{}` | Sesión cerrada. |
| `error` | mensaje amigable | Fallo de OpenAI (por ejemplo rate limit) o una excepción. |

**Relación con la rúbrica "Flux<String>" (decisión propia):** el servicio expone el texto como `Flux<String>`, que viene directo de `chatClient.prompt()...stream().content()`. El controlador solo envuelve cada fragmento en un `ServerSentEvent` con nombre de evento y agrega `card` y `fin` al final. Además existe **`GET /api/chat/stream-texto?conversationId=…&message=…`**, que devuelve `Flux<String>` tal cual (`text/event-stream`), para enseñarlo en clase o probarlo con Postman. Ese endpoint no emite tarjetas. El README explica las dos cosas.

Las llamadas sin streaming (clasificación, extracción y reglas) corren **antes** del stream, en un hilo aparte (`Mono.fromCallable(...).subscribeOn(boundedElastic)`), y luego se encadena el `Flux` de tokens. La `card` se emite **después** del último token. MVC soporta devolver un `Flux` porque Spring AI ya trae Reactor.

### 6.9 Frontend (`resources/static/`)

`index.html`, `styles.css` y `app.js`, sin frameworks.

- **Identidad Volta (actualizado, decisión del usuario):** se usa el kit del usuario en `volta-design/` (ver `volta-design/DESIGN.md`). Paleta: amarillo #FFE000, negro #111111, blanco cálido #F5F5F0 y blanco. Titulares en Arial Black, peso 900, inclinados; interfaz en Arial/Helvetica, sin fuentes externas. Logo y avatar con los SVG del kit (`logo-negro.svg`, `simbolo-*.svg`).
- **Composición:** la página es la tienda del kit (franja "NUEVA COLECCIÓN", navegación, campaña "VISTE TU ENERGÍA.", catálogo y cierre negro), con un **chat flotante**: un botón circular negro con la V amarilla abajo a la derecha abre un panel de chat. En móvil, el panel ocupa toda la pantalla. El kit se copia a `src/main/resources/static/`, y el `index.html` del kit pasa a ser la página principal.
- **Chat:** encabezado con el avatar y el nombre del bot, historial con burbujas (usuario a la derecha, bot a la izquierda con avatar), indicador "escribiendo…" e input con botón de enviar (Enter envía).
- **Streaming:** `fetch` POST, se lee `response.body` con un `ReadableStream`, se separan los eventos SSE a mano y cada `token` se agrega a la burbuja en curso.
- **Tarjeta de resultado:** al recibir `card`, se dibuja debajo de la burbuja una tarjeta con el folio grande, el pedido, el producto y la lista de pasos.
- **Cierre:** al recibir `fin`, el input se desactiva y aparece "Nueva conversación".
- El `conversationId` es un UUID generado en el navegador (`crypto.randomUUID()`) y se guarda en `sessionStorage`.

El aspecto visual exacto es decisión de quien construya, dentro de estas pautas. Se puede revisar con mockups antes de implementarlo.

### 6.10 Configuración (`application.properties`)

```
spring.ai.openai.chat.options.model=gpt-4.1-mini
spring.ai.openai.chat.options.temperature=0.7
spring.ai.openai.chat.options.max-tokens=500
spring.ai.openai.chat.options.presence-penalty=0.4
```

Las propiedades exactas en Spring AI 2.0 (`chat.options.*` frente a `chat.*`) se deben verificar contra la versión. Las llamadas de clasificación y extracción sobrescriben con `temperature 0`.

### 6.11 README

- Qué es el proyecto, cómo correrlo (`.env`, `mvnw spring-boot:run`, abrir `http://localhost:8080`) y la conversación de ejemplo para la demo.
- Justificación de la configuración:
  - **temperature 0.7:** tono de marca variado y energético, sin perder precisión. Los datos no dependen de ella porque vienen de Java.
  - **max-tokens 500:** alcanza para listar tallas, colores y pasos de devolución sin que se vuelva un muro de texto para un público joven en el celular.
  - **presence-penalty 0.4:** que mencione distintos productos y no repita frases.
  - **temperature 0 en clasificación y extracción:** necesitan respuestas exactas y repetibles.
  - **Cambio de `gpt-5-mini` a `gpt-4.1-mini`:** el primero no acepta estos parámetros.
- Diagrama de la arquitectura y a qué rubro de la rúbrica corresponde cada parte.

### 6.12 Pruebas

- **Unitarias, sin modelo:** talla más cercana, todos los casos de devolución, generación de folio, escritura de `devoluciones.json` (en un directorio temporal) y búsqueda sin acentos.
- **Orquestador:** el `ChatClient` se sustituye por un stub o mock para verificar el enrutamiento por intención y las transiciones de estado.
- El `EndpointApplicationTests.contextLoads` actual necesita una API key. Se le pone una key falsa en el perfil de prueba.

## 7. Preparación para el bonus RAG (fase posterior)

- Se agregarán `spring-ai-pgvector-store`, `docker-compose.yml` con `pgvector/pgvector` y un `faq.json` con 15 o más preguntas y respuestas de Volta (envíos, cambios, tallas, tienda física, pagos…).
- El `QuestionAnswerAdvisor` se conecta **solo en el flujo `INFO`**, y `info.st` pide citar "según la base de conocimiento de Volta".
- Para eso, el flujo `INFO` ya existe como componente propio y su `ChatClient` se construye en un solo lugar (`ChatConfig`).

## 8. Lo que se deja a quien construya

- Nombres exactos de clases y métodos dentro de la estructura descrita.
- Redacción de los `.st`, respetando el tono y la regla de no inventar datos.
- Filas extra del catálogo, si se agregan.
- Detalles visuales dentro de las pautas de §6.9.
- Si `card` de stock se implementa o no (la de devolución es obligatoria).
