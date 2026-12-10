# RetailBot Volta

RetailBot es el asistente de Volta, una tienda de ropa urbana. Revisa el stock del catálogo, consulta el estado de pedidos y registra devoluciones elegibles. Las decisiones de negocio se toman en Java; el modelo redacta las respuestas con los datos resultantes.

## Requisitos y ejecución

- Java 25
- La API key de OpenAI
- Docker Desktop abierto (para PostgreSQL con pgvector, ver «RAG con PGVector»)

1. Copia `.env.example` como `.env` y agrega tu clave con el nombre `OPENAI_API_KEY`.
2. Desde la carpeta del proyecto, inicia Spring Boot:

   ```powershell
   .\mvnw.cmd spring-boot:run
   ```

3. Abre <http://localhost:8080>. La portada usa el kit visual de Volta y el botón «Hablar con Volt» de la esquina abre el chat. Los botones «Consultar tallas» de cada prenda y los de la sección Ayuda abren el chat con la pregunta ya escrita. La página <http://localhost:8080/sobre.html> presenta la marca.

Las tarjetas de producto toman precio, colores y tallas con existencia de `GET /api/catalogo`. Ese endpoint resume `catalogo.json`, así que la portada y el bot muestran los mismos datos.

Cada prenda tiene una galería con tres vistas (frente, tres cuartos y espalda). Al pasar el cursor avanza sola; en pantallas táctiles se usan los indicadores. Las fotos de `static/assets/products/` son imágenes de concepto generadas con IA: los detalles que no aparecían en la referencia original, como la espalda, son propuestas y no prendas reales. Los prompts usados están en `docs/volta-productos/prompts-generacion.json`.

La página muestra un saludo local al cargar. La primera llamada al modelo ocurre cuando el cliente envía un mensaje.

## Conversación para la demo

1. Pregunta: «¿Hay Sudadera Volt talla L negra?» El catálogo muestra L agotada y el bot puede ofrecer M, que tiene stock.
2. Pide devolver `PED-441`. El sistema comprueba que existe, está entregado y sigue dentro del plazo; si falta el motivo, el bot lo pregunta.
3. Responde: «Me quedó grande». La devolución se registra con el primer folio `DEV-089` y aparece una tarjeta con los pasos de envío.
4. Pregunta por la devolución de `PED-442`. Se rechaza porque sigue «En camino» y no está entregado.
5. Pregunta por `PED-443`. Se rechaza porque el JSON indica 45 días transcurridos, fuera del plazo de 30 días.
6. Di «No, gracias». Volt se despide, cierra la conversación y la interfaz habilita «Nueva conversación».

Para mostrar la consulta del catálogo, en una conversación nueva:

- «¿Qué camisetas tienes?» → lista la Camiseta Oversize con colores, tallas con stock y precio.
- «La negra en L» → L negra está agotada; ofrece la talla más cercana del mismo color (XL negra).
- «¿Qué más venden aparte de camisetas?» → resume el resto del catálogo con stock.

El catálogo trae las filas del PDF (Sudadera Volt, Jogger Urban, Cap Volt) más los productos que muestra la tienda del kit de marca (Camiseta Oversize, Jeans Holgados, Hoodie Clásico). En cada turno, el log de la app muestra el flujo, el caso y los datos que decidió Java (`flujo=stock caso=AGOTADO_CON_ALTERNATIVA datos=...`), lo que sirve para explicar en la exposición que el modelo no inventa disponibilidad.

`diasTranscurridos` se usa tal como aparece en `pedidos.json`; no se calcula a partir de la fecha. Por eso la demostración da el mismo resultado cualquier día.

## Configuración del modelo

El modelo configurado es `gpt-4.1-mini`, con temperatura `0.7`, máximo de `500` tokens y presencia `0.4`.

- **Temperatura 0.7:** da variedad al tono juvenil de Volt. La disponibilidad, los precios, los pedidos y los folios vienen del código y los JSON, no de la creatividad del modelo.
- **Máximo de 500 tokens:** permite explicar opciones de talla y los pasos de una devolución con una respuesta adecuada para el chat móvil.
- **Presencia 0.4:** reduce la repetición de frases y anima a variar la conversación.
- **Temperatura 0 en clasificación y extracción:** hace más estables las etiquetas y los campos estructurados que usa el código para tomar decisiones.
- **Cambio de `gpt-5-mini` a `gpt-4.1-mini`:** la configuración solicitada combina temperatura `0.7` y presencia `0.4`; el modelo anterior no admite esos parámetros de generación.

Las propiedades de OpenAI están bajo `spring.ai.openai.chat.options.*`, de acuerdo con la metadata de configuración de Spring AI 2.0.1. La API key se carga desde el entorno o desde `.env` al iniciar la aplicación.

## Datos de devoluciones

Las devoluciones se escriben en `./data/devoluciones.json`, relativo al directorio desde el que se ejecuta la app. El directorio se crea si hace falta y cada registro reescribe el arreglo JSON de forma sincronizada.

Por defecto, `retailbot.devoluciones.reiniciar-al-arrancar=true` vacía ese archivo al iniciar para repetir la demo desde `DEV-089`. Cámbialo a `false` para conservar devoluciones entre reinicios; el siguiente folio continúa después del mayor ya guardado.

## Streaming

La interfaz usa `POST /api/chat/stream` con JSON `{ "conversationId": "…", "message": "…" }`. El servidor emite eventos `token`, opcionalmente `card`, y `fin` cuando la sesión se cierra. Si el modelo falla durante el flujo, emite un evento `error` con un mensaje amigable.

También está `GET /api/chat/stream-texto?conversationId=…&message=…`, que devuelve el `Flux<String>` tal cual como texto plano en streaming (`text/plain`; en SSE se perderían los espacios iniciales de cada fragmento), sin tarjetas ni eventos de cierre. Este endpoint es útil para inspeccionar el flujo con una herramienta HTTP.

```text
navegador (index.html + app.js)
        │ POST /api/chat/stream
        ▼
ChatController ──► RetailBotService ──► IntentClassifier
                         │                    │
                         ├─ estado pendiente  └─ .entity() a temperatura 0
                         ├─ flujos por intención
                         │   ├─ stock ───────► catalogo.json
                         │   ├─ rastreo ─────► pedidos.json
                         │   └─ devolución ─► pedidos.json + devoluciones.json
                         └─ ChatClient + memoria ──► tokens SSE
```

## RAG con PGVector (bonus)

Para preguntas generales (envíos, pagos, tienda, horarios, política de devoluciones, tallas, cuidado, factura, contacto) Volt consulta una base de conocimiento:

1. `data/faq.json` tiene 18 preguntas y respuestas de Volta. **Son datos de ejemplo**: Volta es una tienda ficticia.
2. Al arrancar, `FaqLoader` convierte cada entrada en un *embedding* (un vector de 1536 números que representa su significado, calculado con `text-embedding-3-small` de OpenAI) y lo guarda en PostgreSQL con la extensión **pgvector** (tabla `vector_store`). Cada entrada tiene un id fijo, así que reiniciar no duplica filas.
3. Cuando el clasificador manda un mensaje al flujo `INFO`, `QuestionAnswerAdvisor` calcula el embedding de la pregunta, busca en pgvector los 3 fragmentos más parecidos (similitud coseno ≥ 0.45; medido: las preguntas relacionadas puntúan 0.49 o más y las ajenas, como «¿venden tenis?», no pasan de 0.39) y los agrega al mensaje con la plantilla `prompts/rag-contexto.st`.
4. El modelo responde solo con esos fragmentos y cita «según la base de conocimiento de Volta». Si no hay nada parecido, dice que no tiene el dato.

Stock, rastreo y devoluciones **no** usan el RAG: siguen leyendo los JSON y las reglas siguen en Java. La memoria de la conversación guarda el mensaje original del cliente, no el aumentado con el FAQ (el advisor de memoria corre antes que el del RAG).

```text
cliente: "¿hacen envíos a Mazatlán?"  ──► clasificación: INFO
        ▼
InfoFlow ──► ChatClient + QuestionAnswerAdvisor ──► embedding de la pregunta
                                                  ▼
                                   PostgreSQL + pgvector ──► top 3 del FAQ
        ▼
respuesta que cita la base de conocimiento ──► tokens SSE
```

**Arranque:** abre Docker Desktop antes de `.\mvnw.cmd spring-boot:run`. Spring Boot levanta solo el contenedor `pgvector/pgvector:pg17` definido en `compose.yaml` (en Docker Desktop aparece como el grupo «volta», con el contenedor `volta-pgvector-1`). Si Docker no está abierto, la app falla al arrancar con un error de Docker Compose: ábrelo y vuelve a correrla.

**Comprobar que el FAQ está indexado:**

```powershell
docker compose exec pgvector psql -U volta -d volta -c "select count(*) from vector_store;"
```

Debe devolver `18`. En el log de arranque aparece `RAG: 18 entradas del FAQ indexadas`.

## Organización por rubro

| Rubro | Componentes del proyecto |
|---|---|
| R1 · Integración con Spring AI | `src/main/java/com/example/endpoint/config/`, `src/main/java/com/example/endpoint/service/IntentClassifier.java`, `src/main/java/com/example/endpoint/service/Extractor.java` |
| R2 · Prompts y clasificación | `src/main/resources/prompts/*.st`, `src/main/java/com/example/endpoint/model/Intencion.java`, `src/main/java/com/example/endpoint/model/ClasificacionIntencion.java` |
| R3 · Reglas de negocio | `src/main/java/com/example/endpoint/service/StockService.java`, `src/main/java/com/example/endpoint/service/DevolucionService.java`, `src/main/java/com/example/endpoint/repository/`, `src/main/java/com/example/endpoint/state/`, `src/main/resources/data/*.json` |
| R4 · Respuesta en streaming | `src/main/java/com/example/endpoint/controller/ChatController.java`, `src/main/java/com/example/endpoint/controller/CatalogoController.java`, `src/main/java/com/example/endpoint/service/RetailBotService.java`, `src/main/resources/static/app.js` y el panel flotante de chat |
| R5 · Pruebas y documentación | `src/test/java/`, este `README.md` |
| Bonus · RAG con PGVector | `compose.yaml`, `src/main/resources/data/faq.json`, `src/main/java/com/example/endpoint/rag/FaqLoader.java`, `ChatConfig.ragAdvisor`, `src/main/resources/prompts/rag-contexto.st` |

## Pruebas

Ejecuta la suite con:

```powershell
.\mvnw.cmd test
```

Las pruebas usan una API key falsa para cargar el contexto y sustituyen los clientes conversacionales con mocks. No requieren ni llaman a OpenAI.
