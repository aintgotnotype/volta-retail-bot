# RAG con PGVector — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Que el flujo INFO de Volt responda preguntas generales desde un FAQ de 18 entradas indexado en PostgreSQL + pgvector, citando «según la base de conocimiento de Volta».

**Architecture:** Spring Boot levanta `pgvector/pgvector` con `compose.yaml`. Al arrancar, un `ApplicationRunner` carga `faq.json` en el `PgVectorStore`, que calcula los embeddings con OpenAI. Un `QuestionAnswerAdvisor` construido en `ChatConfig` se agrega por petición en `RetailBotService.stream()` solo cuando el flujo es `info`.

**Tech Stack:** Spring Boot 4.1.1, Spring AI 2.0.1 (`spring-ai-starter-vector-store-pgvector`, `spring-ai-vector-store-advisor`), `spring-boot-docker-compose`, OpenAI `text-embedding-3-small`, Java 25, JUnit 5 + Mockito.

**Spec:** `docs/superpowers/specs/2026-12-09-rag-pgvector-design.md`

## Global Constraints

- RAG solo en el flujo `info`. Stock, rastreo y devolución no cambian su comportamiento.
- Cero prompts en Java: todo texto para el modelo va en `src/main/resources/prompts/*.st`.
- Embeddings: `text-embedding-3-small`, `dimensions=1536`, `distance-type=COSINE_DISTANCE`, `initialize-schema=true`.
- Búsqueda: `retailbot.rag.top-k=3`, `retailbot.rag.umbral=0.5`.
- FAQ: exactamente las 18 entradas de la sección 6 del spec, textos tal cual (Culiacán, OXXO, `volta_mx@gmail.com`).
- La memoria de conversación guarda el mensaje original del cliente, nunca el aumentado con el FAQ.
- `.\mvnw.cmd test` corre sin Docker ni OpenAI.
- Nunca leer, imprimir ni commitear `.env`.
- Commits con el trailer `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`. Push solo con OK explícito del usuario.

## Review Focus

1. Pregunta general sin respuesta en el FAQ (p. ej. «¿venden tenis?»): el bot dice que no tiene el dato, no inventa. Cubierto por `rag-contexto.st` + prueba manual en Task 4.
2. Reiniciar la app dos veces: `vector_store` sigue con 18 filas, sin duplicados. Cubierto por `idsSonEstables` (Task 2) + `select count(*)` en Task 4.
3. Pregunta de devolución con palabras del FAQ («¿cuál es la política de devoluciones de PED-441?»): debe ir al flujo de devolución con reglas Java, no al RAG. Cubierto por `soloInfoUsaRag` (Task 3) + prueba manual en Task 4.
4. Orden de advisors: si el RAG corre antes que la memoria, el FAQ se guarda como texto del cliente. Cubierto por `ragCorreDespuesDeMemoria` (Task 3).
5. Docker Desktop apagado: la app no arranca. Es un fallo esperado, pero el README debe decirlo y explicar el arreglo (Task 4).

---

### Task 1: Infraestructura pgvector

**Files:**
- Create: `compose.yaml`
- Modify: `pom.xml`, `src/main/resources/application.properties`, `src/test/resources/application.properties`, `src/test/java/com/example/endpoint/EndpointApplicationTests.java`

**Interfaces:**
- Produces: un bean `VectorStore` (PgVectorStore) en runtime; en pruebas, `VectorStore` simulado con `@MockitoBean`.

- [ ] **Step 1: Agregar dependencias a `pom.xml`**
  `org.springframework.ai:spring-ai-starter-vector-store-pgvector`, `org.springframework.ai:spring-ai-vector-store-advisor` (versiones del BOM) y `org.springframework.boot:spring-boot-docker-compose` con `<scope>runtime</scope><optional>true</optional>`.

- [ ] **Step 2: Crear `compose.yaml`**

```yaml
services:
  pgvector:
    image: pgvector/pgvector:pg17
    environment:
      POSTGRES_DB: volta
      POSTGRES_USER: volta
      POSTGRES_PASSWORD: volta
    ports:
      - "5432:5432"
    labels:
      org.springframework.boot.service-connection: postgres
    volumes:
      - volta-pgdata:/var/lib/postgresql/data
volumes:
  volta-pgdata:
```

- [ ] **Step 3: Propiedades de runtime** en `application.properties`: las cuatro `spring.ai.*` de Global Constraints, más `retailbot.rag.top-k=3` y `retailbot.rag.umbral=0.5`.

- [ ] **Step 4: Perfil de prueba sin Docker**
  En `src/test/resources/application.properties` agregar `spring.docker.compose.enabled=false` y excluir la autoconfiguración de DataSource y de PgVectorStore con `spring.autoconfigure.exclude` (usar los nombres de clase reales de Boot 4.1 / Spring AI 2.0.1). En `EndpointApplicationTests`, agregar `@MockitoBean VectorStore vectorStore`.

- [ ] **Step 5: Verificar**
  Run: `.\mvnw.cmd test`
  Expected: `Tests run: 47, Failures: 0, Errors: 0` y `BUILD SUCCESS`, sin Docker corriendo.

- [ ] **Step 6: Commit** — `build: pgvector con docker compose y perfil de prueba sin base`

### Task 2: FAQ y carga en el VectorStore

**Files:**
- Create: `src/main/resources/data/faq.json`, `src/main/java/com/example/endpoint/model/EntradaFaq.java`, `src/main/java/com/example/endpoint/rag/FaqLoader.java`
- Test: `src/test/java/com/example/endpoint/rag/FaqLoaderTest.java`

**Interfaces:**
- Consumes: `VectorStore` (Task 1), el `ObjectMapper` existente (`retailBotJsonObjectMapper`).
- Produces: `record EntradaFaq(String id, String tema, String pregunta, String respuesta)`; `@Component FaqLoader implements ApplicationRunner` con `List<Document> documentos()` y `run(ApplicationArguments)` que llama `vectorStore.add(documentos())` y registra `RAG: {n} entradas del FAQ indexadas`.

- [ ] **Step 1: Crear `faq.json`**: arreglo de 18 objetos `{id, tema, pregunta, respuesta}` con ids `faq-01` … `faq-18`, en el orden y con el texto de la tabla del spec §6.

- [ ] **Step 2: Escribir pruebas que fallan** en `FaqLoaderTest`, construyendo `new FaqLoader(new ClassPathResource("data/faq.json"), objectMapper, mock(VectorStore.class))`:
  - `tieneAlMenos15Entradas`: `documentos().size() >= 15` (y `== 18`).
  - `ningunaVacia`: cada `Document.getText()` contiene `"Pregunta: "` y `"Respuesta: "` y no está en blanco; metadatos `id` y `tema` presentes.
  - `idsSonEstables`: los ids de dos llamadas a `documentos()` son iguales, y el id de `faq-01` es `UUID.nameUUIDFromBytes("volta-faq:faq-01".getBytes(UTF_8)).toString()`.
  - `runIndexaTodo`: `run(null)` llama `vectorStore.add` una vez con 18 documentos (ArgumentCaptor).

- [ ] **Step 3: Verificar que fallan**
  Run: `.\mvnw.cmd test -Dtest=FaqLoaderTest`
  Expected: errores de compilación por `FaqLoader` y `EntradaFaq` inexistentes.

- [ ] **Step 4: Implementar `EntradaFaq` y `FaqLoader`**
  Constructor `FaqLoader(@Value("classpath:data/faq.json") Resource faq, ObjectMapper objectMapper, VectorStore vectorStore)`. Texto del documento: `"Pregunta: " + pregunta + "\nRespuesta: " + respuesta`. Id: `UUID.nameUUIDFromBytes(("volta-faq:" + id).getBytes(UTF_8))`, para que PgVectorStore haga upsert al reiniciar.

- [ ] **Step 5: Verificar**
  Run: `.\mvnw.cmd test`
  Expected: `Tests run: 51`, `BUILD SUCCESS`.

- [ ] **Step 6: Commit** — `feat: FAQ de Volta indexado en pgvector al arrancar`

### Task 3: QuestionAnswerAdvisor solo en INFO

**Files:**
- Create: `src/main/resources/prompts/rag-contexto.st`
- Modify: `src/main/java/com/example/endpoint/config/ChatConfig.java`, `src/main/java/com/example/endpoint/service/RetailBotService.java`, `src/main/resources/prompts/info.st`, `src/main/resources/prompts/clasificacion.st`
- Test: `src/test/java/com/example/endpoint/service/RetailBotServiceTest.java`, `src/test/java/com/example/endpoint/config/ChatConfigTest.java` (nuevo), `src/test/java/com/example/endpoint/config/PromptsTest.java`

**Interfaces:**
- Consumes: `VectorStore` (Task 1).
- Produces: bean `@Bean Advisor ragAdvisor(VectorStore, ResourceLoader, @Value("${retailbot.rag.top-k}") int, @Value("${retailbot.rag.umbral}") double)` en `ChatConfig`, que devuelve `QuestionAnswerAdvisor` con `SearchRequest.builder().topK(k).similarityThreshold(umbral)` y `PromptTemplate` cargado de `classpath:prompts/rag-contexto.st`. `RetailBotService` recibe `@Qualifier("ragAdvisor") Advisor ragAdvisor` como último parámetro del constructor y expone `List<Advisor> advisorsExtra(Respuesta respuesta)` (visibilidad de paquete).

- [ ] **Step 1: Escribir `rag-contexto.st`** con los placeholders `{query}` y `{question_answer_context}`. Instrucciones:
  - Usar solo la información de la base de conocimiento de Volta para temas de envíos, pagos, tienda, devoluciones, tallas, cuidado y contacto.
  - Si la respuesta sale de ahí, decirlo con «según la base de conocimiento de Volta».
  - Si el contexto está vacío o no responde la pregunta, decir que no se tiene ese dato y no inventarlo.

- [ ] **Step 2: Escribir pruebas que fallan**
  - En `RetailBotServiceTest`, pasar `ragAdvisor = mock(Advisor.class)` al constructor. Prueba `soloInfoUsaRag`: `advisorsExtra(new Respuesta("info", Map.of(), null, false))` es `List.of(ragAdvisor)`; para `"stock"`, `"devolucion"`, `"rastreo"`, `"charla"` y `"cierre"` es vacía.
  - En `ChatConfigTest`, prueba `ragCorreDespuesDeMemoria`: el `Advisor` de `new ChatConfig().ragAdvisor(mock(VectorStore.class), new DefaultResourceLoader(), 3, 0.5)` tiene `getOrder()` mayor que `MessageChatMemoryAdvisor.builder(MessageWindowChatMemory.builder().build()).build().getOrder()`.
  - En `PromptsTest`, `rag-contexto.st` existe y contiene `{question_answer_context}` y `{query}`.

- [ ] **Step 3: Verificar que fallan**
  Run: `.\mvnw.cmd test -Dtest=RetailBotServiceTest,ChatConfigTest,PromptsTest`
  Expected: fallos de compilación (`advisorsExtra` y `ragAdvisor` no existen).

- [ ] **Step 4: Implementar**
  - Agregar `ragAdvisor` en `ChatConfig`. Si el orden por defecto no cumple `ragCorreDespuesDeMemoria`, fijar `.order(...)` en el builder.
  - En `stream()`, después de `.advisors(a -> a.param(...))`, agregar `.advisors(advisorsExtra(respuesta))`.
  - `advisorsExtra` devuelve `List.of(ragAdvisor)` si `respuesta.prompt()` es `"info"`, si no `List.of()`.

- [ ] **Step 5: Ajustar prompts**
  - `info.st`: quitar «si pregunta por envíos… dilo con transparencia» y remitir a la base de conocimiento (el contexto lo añade el advisor). Conservar el bloque CATÁLOGO para «qué venden».
  - `clasificacion.st`: agregar ejemplos INFO para «¿cuánto cuesta el envío?», «¿aceptan OXXO?», «¿dónde está la tienda?», «¿cómo pido factura?» y «¿cómo lavo la sudadera?». Que «quiero devolver PED-441» siga siendo DEVOLUCION.

- [ ] **Step 6: Verificar**
  Run: `.\mvnw.cmd test`
  Expected: `Tests run: 54`, `BUILD SUCCESS`.

- [ ] **Step 7: Commit** — `feat: QuestionAnswerAdvisor con pgvector en el flujo INFO`

### Task 4: Tienda física, README y prueba real

**Files:**
- Modify: `src/main/resources/static/sobre.html`, `README.md`

- [ ] **Step 1: Restaurar la tienda física** en `sobre.html`: el `.about-lead` termina en «…con una identidad que se hace notar, en línea y en nuestra tienda de Culiacán.»

- [ ] **Step 2: Sección «RAG con PGVector» en el README**
  - Qué es (embeddings, pgvector, `QuestionAnswerAdvisor`) en unas 6 líneas, con el diagrama del spec §2.
  - Requisito: abrir Docker Desktop antes de `.\mvnw.cmd spring-boot:run`. Si no está abierto, la app falla al arrancar.
  - El FAQ (`data/faq.json`, 18 entradas) contiene datos de ejemplo.
  - Comprobación: `docker compose exec pgvector psql -U volta -d volta -c "select count(*) from vector_store;"` → `18`.
  - Agregar a la tabla de rubros una fila «Bonus · RAG» con `FaqLoader`, `ChatConfig.ragAdvisor`, `rag-contexto.st` y `compose.yaml`.

- [ ] **Step 3: Prueba real** (Docker Desktop abierto y `.env` con la clave)
  - Arrancar con `.\mvnw.cmd spring-boot:run`. Expected: log `RAG: 18 entradas del FAQ indexadas`.
  - En el navegador:
    - «¿Cuánto cuesta el envío?» → $99, gratis desde $999, y cita la base de conocimiento.
    - «¿Dónde está su tienda?» → Culiacán.
    - «¿Venden tenis?» → no tiene el dato, sin inventar.
    - «Quiero devolver PED-441» → flujo de devolución normal, con la pregunta del motivo.
  - Reiniciar la app y volver a contar las filas: debe seguir en 18.

- [ ] **Step 4: Verificar suite** — `.\mvnw.cmd test` → `BUILD SUCCESS`.

- [ ] **Step 5: Commit** — `docs: RAG en README y tienda física en Sobre Volta`. Pedir OK al usuario antes de hacer push.
