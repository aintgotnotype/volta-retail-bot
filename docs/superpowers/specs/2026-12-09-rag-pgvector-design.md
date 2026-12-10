# RetailBot Volta — Bonus RAG con PGVector

Fecha: 2026-12-09 · Complementa `2026-12-09-retailbot-design.md` (§7).

## 1. Intención

El PDF ofrece +15 puntos por indexar al menos 15 preguntas y respuestas del negocio en un VectorStore con PGVector, usar `spring-ai-pgvector-store` y `QuestionAnswerAdvisor`, y hacer que el bot cite que la información viene de la base de conocimiento de Volta.

Hoy, si el cliente pregunta por envíos, pagos u horarios, Volt dice con honestidad que no tiene el dato. Con el RAG va a poder contestar desde un FAQ de Volta.

## 2. Cómo funciona (explicación corta para la exposición)

1. `faq.json` contiene las preguntas y respuestas de Volta.
2. Al arrancar, cada pregunta con su respuesta se convierte en un **embedding**: un vector de 1536 números que representa su significado. Lo calcula OpenAI (`text-embedding-3-small`).
3. Los vectores se guardan en PostgreSQL con la extensión **pgvector**, en la tabla `vector_store`.
4. Cuando llega una pregunta general, `QuestionAnswerAdvisor` calcula el embedding de la pregunta, busca en Postgres los fragmentos más parecidos (similitud coseno) y los agrega al prompt.
5. El modelo responde solo con esos fragmentos y dice que vienen de la base de conocimiento de Volta.

```text
cliente: "¿hacen envíos a Mazatlán?"
   │  clasificación → INFO
   ▼
InfoFlow ──► ChatClient + QuestionAnswerAdvisor
                  │ embedding de la pregunta
                  ▼
             PostgreSQL + pgvector  ──► top 3 del FAQ (similitud ≥ umbral)
                  │
                  ▼
             modelo responde citando la base de conocimiento ──► tokens SSE
```

## 3. Metas, no metas y anti-metas

**Metas**
- RAG funcionando con PGVector real en Docker, conectado solo al flujo `INFO`.
- FAQ de 18 entradas (mínimo pedido: 15), marcadas como datos de ejemplo.
- Que la respuesta cite «según la base de conocimiento de Volta».
- Que `.\mvnw.cmd spring-boot:run` levante el contenedor solo, sin comandos extra de Docker.
- Que las pruebas sigan corriendo sin Docker ni OpenAI.

**No metas**
- Usar el RAG en stock, rastreo o devoluciones. Esos flujos siguen leyendo los JSON y las reglas siguen en Java.
- Una interfaz para editar el FAQ.
- Respaldo en memoria si Postgres no está disponible (opción descartada, ver §4).

**Anti-metas (sería un fracaso aunque funcione)**
- Que el FAQ contradiga las reglas reales: el plazo de devolución debe ser 30 días tras la entrega y no se apartan prendas.
- Que el bot invente datos cuando la búsqueda no encuentra nada parecido. En ese caso debe decir que no tiene el dato, como hoy.
- Que el texto del FAQ quede guardado en la memoria de la conversación como si lo hubiera escrito el cliente.

## 4. Enfoques considerados

| Enfoque | A favor | En contra |
|---|---|---|
| **1. Solo pgvector en Docker (elegido)** | Es exactamente lo que pide el PDF. Fácil de explicar. Spring Boot levanta el contenedor solo. | Si Docker Desktop no está abierto, la app no arranca. |
| 2. pgvector con respaldo en memoria | La demo sobrevive aunque falle Docker. | Más código, y en clase podría estar usando el respaldo sin que se note. |
| 3. Postgres nativo en Windows | Sin Docker. | Instalar pgvector en Windows es complicado; Docker ya está instalado. |

El usuario no eligió explícitamente; se toma el enfoque 1 por recomendación. Diseño y FAQ aprobados por el usuario el 2026-12-09.

## 5. Diseño

### 5.1 Infraestructura
- `compose.yaml` en la raíz con un servicio `pgvector/pgvector:pg17`: base `volta`, usuario y contraseña de desarrollo, puerto 5432 y un volumen con nombre.
- Dependencia `spring-boot-docker-compose` (scope runtime/optional): al correr la app, Spring Boot arranca el contenedor y configura la conexión.
- La imagen `pgvector/pgvector` no se reconoce sola como Postgres; se le pone la etiqueta `org.springframework.boot.service-connection: postgres`.

### 5.2 Dependencias y configuración
- `spring-ai-starter-vector-store-pgvector` y `spring-ai-vector-store-advisor` (este trae `QuestionAnswerAdvisor`). Las versiones vienen del BOM 2.0.1.
- Propiedades:
  - `spring.ai.openai.embedding.options.model=text-embedding-3-small`
  - `spring.ai.vectorstore.pgvector.initialize-schema=true`
  - `spring.ai.vectorstore.pgvector.dimensions=1536`
  - `spring.ai.vectorstore.pgvector.distance-type=COSINE_DISTANCE`
- Búsqueda: `topK=3` y umbral de similitud `0.5`, en propiedades `retailbot.rag.*` para poder ajustarlos sin tocar código.

### 5.3 Carga del FAQ
- `src/main/resources/data/faq.json`: lista de `{ id, tema, pregunta, respuesta }`.
- Un componente carga el FAQ al arrancar (`ApplicationRunner`). Cada entrada se convierte en un `Document` con texto `Pregunta: … / Respuesta: …` y metadatos `id` y `tema`.
- El id de cada `Document` es un UUID determinista calculado a partir del `id` del FAQ. Así, al reiniciar la app se actualizan las mismas filas en vez de duplicarse (PgVectorStore hace upsert por id).
- Un log indica cuántas entradas se indexaron.

### 5.4 Conexión al flujo INFO
- `QuestionAnswerAdvisor` se construye una vez en `ChatConfig` con el `VectorStore` y un `SearchRequest` (topK y umbral).
- En `RetailBotService.stream()` se agrega ese advisor **solo** cuando la respuesta es del flujo `info`. Los demás flujos no cambian.
- La consulta de búsqueda es el mensaje del cliente. Ya se envía limpio como mensaje de usuario desde el arreglo de memoria anterior.
- Hay que confirmar el orden de los advisors: la memoria debe guardar el mensaje original del cliente, no el mensaje aumentado con el FAQ (anti-meta de §3). Si el orden por defecto no lo garantiza, se fija explícitamente.
- `info.st` cambia:
  - Si hay información de la base de conocimiento, responder con ella y citar «según la base de conocimiento de Volta».
  - Si no la hay, decir que no se tiene ese dato y ofrecer stock, rastreo o devoluciones.
  - El catálogo con stock sigue disponible para preguntas tipo «qué venden».
  - Si la plantilla de contexto del advisor necesita texto propio, va en un `.st` nuevo (`rag-contexto.st`) para cumplir «cero prompts en Java».

### 5.5 Clasificación
- Revisar que `clasificacion.st` mande a `INFO` las preguntas de envíos, pagos, horarios, tienda física, facturación y cuidado de prendas. Agregar ejemplos si hace falta.

### 5.6 Corrección relacionada
- El PDF dice que Volta vende «en línea y en tienda física». Se restaura esa frase en `sobre.html`, que se había quitado por error, ahora respaldada por el FAQ.

### 5.7 Pruebas
- Perfil de prueba: `spring.docker.compose.enabled=false` y un `VectorStore` simulado (mock), para no necesitar Postgres ni OpenAI.
- `FaqLoaderTest`: el FAQ tiene 15 entradas o más, ninguna vacía, y los ids de documento son estables entre ejecuciones.
- `RetailBotServiceTest`: el flujo `info` usa el advisor del RAG y los flujos de stock y devolución no.
- `PromptsTest`: `info.st` se renderiza.
- Prueba manual con Docker y la API key real: pregunta de envío (cita la base), pregunta sin respuesta en el FAQ (dice que no tiene el dato), y una conversación de devolución intacta.

### 5.8 README
- Sección «RAG con PGVector»: qué es, cómo se arranca (abrir Docker Desktop antes), qué contiene el FAQ, que los datos son de ejemplo, y cómo comprobarlo en la base (`select count(*) from vector_store`).

## 6. FAQ propuesto (datos de ejemplo)

Volta es una tienda inventada, así que estos datos son de ejemplo. Son coherentes con el PDF y con las reglas del bot. El usuario los revisará y corregirá lo que le parezca raro.

| # | Tema | Pregunta | Respuesta |
|---|---|---|---|
| 1 | envíos | ¿Hacen envíos a todo México? | Sí, enviamos a todo México por paquetería. Llega en 3 a 6 días hábiles. |
| 2 | envíos | ¿Cuánto cuesta el envío? | $99 MXN. Es gratis en compras desde $999 MXN. |
| 3 | envíos | ¿Cómo rastreo mi pedido? | Con tu número de pedido (por ejemplo PED-441), aquí en el chat con Volt. |
| 4 | pagos | ¿Qué formas de pago aceptan? | Tarjeta de débito o crédito, PayPal, transferencia y pago en efectivo en OXXO. |
| 5 | pagos | ¿Tienen meses sin intereses? | Sí, 3 meses sin intereses en compras desde $1,500 MXN con tarjetas de crédito participantes. |
| 6 | tienda | ¿Tienen tienda física? | Sí, tenemos tienda física en Culiacán, Sinaloa, además de la tienda en línea. |
| 7 | tienda | ¿Cuál es el horario de la tienda? | Lunes a sábado de 11:00 a 20:00 y domingo de 12:00 a 18:00. |
| 8 | tienda | ¿Puedo recoger mi pedido en tienda? | Sí, sin costo. Tu pedido está listo en 24 horas; muestra tu número de pedido al recogerlo. |
| 9 | devoluciones | ¿Cuál es la política de devoluciones? | Puedes devolver dentro de los 30 días posteriores a la entrega, con la prenda sin uso y con etiquetas. Después de registrar la devolución tienes 5 días para enviar el paquete. |
| 10 | devoluciones | ¿Puedo cambiar de talla? | Sí: registra la devolución y haz un pedido nuevo con la talla que quieres. En la tienda física el cambio es directo si hay existencia. |
| 11 | devoluciones | ¿Cuándo me regresan mi dinero? | El reembolso se hace al mismo método de pago, de 5 a 10 días hábiles después de que recibimos el paquete. |
| 12 | devoluciones | ¿El envío de la devolución tiene costo? | No, te mandamos la guía de envío gratis por correo junto con tu folio. |
| 13 | tallas | ¿Cómo elijo mi talla? | Nuestras prendas son de corte amplio (oversize). Si prefieres un ajuste regular, pide una talla menos de la que usas normalmente. |
| 14 | cuidado | ¿Cómo lavo mis prendas? | Lava en frío y al revés, sin cloro, y no uses secadora en las prendas con estampado. |
| 15 | inventario | ¿Cuándo llegan las tallas agotadas? | Reponemos inventario cada 2 a 4 semanas. Pregúntale a Volt por el modelo que te interesa para ver lo disponible hoy. |
| 16 | pedidos | ¿Pueden apartarme una prenda? | Por ahora no apartamos prendas; la existencia se confirma al momento de la compra. |
| 17 | facturación | ¿Puedo pedir factura? | Sí, desde el enlace de tu correo de confirmación, dentro del mismo mes de tu compra. |
| 18 | contacto | ¿Cómo hablo con una persona? | Escríbenos a hola@volta.example; respondemos en menos de 24 horas hábiles. |

Notas:
- El #9 coincide con la regla de 30 días y con los «5 días para enviar el paquete» del ejemplo del PDF.
- El #16 coincide con la regla del bot de no ofrecer apartados.
- Ciudad (Culiacán) y pago en OXXO: ajustes del usuario. El correo usa el dominio reservado `.example` (decisión del usuario) para que no apunte a nadie real.

## 7. Lo que queda a quien construya

- Nombres de clases dentro de la estructura descrita.
- Redacción final de `info.st` y del `.st` de contexto, si hace falta.
- Ajustar el umbral de similitud si en la prueba manual deja fuera preguntas obvias o mete respuestas que no vienen al caso.
- El mecanismo exacto para que la memoria guarde el mensaje sin aumentar (orden de advisors u otra forma), siempre que se cumpla la anti-meta.
