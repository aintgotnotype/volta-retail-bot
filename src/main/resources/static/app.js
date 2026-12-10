(() => {
  const storageKey = "retailbot.conversationId";
  const form = document.querySelector("#chat-form");
  const input = document.querySelector("#message-input");
  const sendButton = document.querySelector("#send-button");
  const newButton = document.querySelector("#new-conversation");
  const messages = document.querySelector("#messages");
  const conversation = document.querySelector("#conversation");
  const launcher = document.querySelector("#chat-launcher");
  const chatDialog = document.querySelector("#chat-dialog");
  const closeButton = document.querySelector("#chat-close");
  // Menú móvil (todas las páginas).
  function setupMenu() {
    const menuToggle = document.querySelector(".menu-toggle");
    const mainNav = document.querySelector("#main-nav");
    if (!menuToggle || !mainNav) return;
    const setMenu = (open) => {
      mainNav.classList.toggle("is-open", open);
      menuToggle.setAttribute("aria-expanded", String(open));
    };
    menuToggle.addEventListener("click", () => setMenu(!mainNav.classList.contains("is-open")));
    mainNav.addEventListener("click", (event) => { if (event.target.closest("a")) setMenu(false); });
    document.addEventListener("keydown", (event) => {
      if (event.key === "Escape" && mainNav.classList.contains("is-open")) { setMenu(false); menuToggle.focus(); }
    });
  }
  setupMenu();
  if (!form) return; // Páginas sin chat (Sobre Volta).

  let conversationId = sessionStorage.getItem(storageKey) || crypto.randomUUID();
  sessionStorage.setItem(storageKey, conversationId);

  function scrollToBottom() {
    conversation.scrollTop = conversation.scrollHeight;
  }

  function addMessage(role, text = "") {
    const row = document.createElement("div");
    row.className = `message-row ${role}`;
    if (role.startsWith("bot")) {
      const avatar = document.createElement("span");
      avatar.className = "message-avatar";
      const symbol = document.createElement("img");
      symbol.src = "/assets/simbolo-amarillo.svg";
      symbol.alt = "";
      avatar.append(symbol);
      row.append(avatar);
    }
    const bubble = document.createElement("div");
    bubble.className = "bubble";
    bubble.textContent = text;
    row.append(bubble);
    messages.append(row);
    scrollToBottom();
    return { row, bubble };
  }

  function showWelcome() {
    addMessage("bot", "Hola, soy Volt. Te ayudo a consultar tallas, seguir tu pedido o revisar una devolución. ¿Qué necesitas?");
  }

  function setBusy(busy) {
    input.disabled = busy;
    sendButton.disabled = busy;
    if (busy) input.setAttribute("aria-busy", "true");
    else input.removeAttribute("aria-busy");
  }

  function addTypingIndicator() {
    const message = addMessage("bot");
    const indicator = document.createElement("span");
    indicator.className = "typing";
    indicator.setAttribute("aria-label", "escribiendo");
    for (let index = 0; index < 3; index += 1) indicator.append(document.createElement("span"));
    message.bubble.append(indicator);
    setZap(message.row, true);
    return message;
  }

  // El rayo de Volt se "electrifica" mientras responde.
  const headerAvatar = document.querySelector(".chat-avatar");
  function setZap(row, on) {
    row?.querySelector(".message-avatar")?.classList.toggle("is-zapping", on);
    headerAvatar?.classList.toggle("is-zapping", on);
  }

  // Máquina de escribir: el modelo manda tokens muy rápido; aquí se muestran a ritmo de lectura.
  const MS_POR_TICK = 30;
  function createTypewriter(bubble) {
    const queue = [];
    let timer = null;
    let started = false;
    let waiters = [];
    const tick = () => {
      if (!queue.length) {
        clearInterval(timer);
        timer = null;
        waiters.forEach((resolve) => resolve());
        waiters = [];
        return;
      }
      if (!started) { bubble.textContent = ""; started = true; }
      // Si se acumula mucho texto, acelera un poco para no quedarse muy atrás.
      const step = 1 + Math.floor(queue.length / 150);
      bubble.textContent += queue.splice(0, step).join("");
      scrollToBottom();
    };
    return {
      push(text) {
        queue.push(...Array.from(text));
        if (!timer) timer = setInterval(tick, MS_POR_TICK);
      },
      idle() {
        return timer ? new Promise((resolve) => waiters.push(resolve)) : Promise.resolve();
      },
      stop() {
        clearInterval(timer);
        timer = null;
        queue.length = 0;
        waiters.forEach((resolve) => resolve());
        waiters = [];
      }
    };
  }

  function addCard(card) {
    if (!card || card.tipo !== "devolucion") return;
    const section = document.createElement("section");
    section.className = "result-card";
    section.setAttribute("aria-label", "Confirmación de devolución");

    const kicker = document.createElement("p");
    kicker.className = "card-kicker";
    kicker.textContent = "DEVOLUCIÓN REGISTRADA";
    section.append(kicker);

    const folio = document.createElement("p");
    folio.className = "card-folio";
    folio.textContent = card.folio || "";
    section.append(folio);

    const details = document.createElement("div");
    details.className = "card-details";
    appendDetail(details, "PEDIDO", card.pedido);
    appendDetail(details, "PRODUCTO", card.producto);
    section.append(details);

    const motivo = document.createElement("p");
    motivo.className = "card-motive";
    motivo.textContent = card.motivo ? `Motivo: ${card.motivo}` : "";
    section.append(motivo);

    const steps = document.createElement("ol");
    steps.className = "card-steps";
    (Array.isArray(card.pasos) ? card.pasos : []).forEach((step) => {
      const item = document.createElement("li");
      item.textContent = step;
      steps.append(item);
    });
    section.append(steps);
    messages.append(section);
    scrollToBottom();
  }

  function appendDetail(container, label, value) {
    const item = document.createElement("div");
    const heading = document.createElement("span");
    heading.className = "card-detail-label";
    heading.textContent = label;
    const text = document.createElement("span");
    text.className = "card-detail-value";
    text.textContent = value || "—";
    item.append(heading, text);
    container.append(item);
  }

  function parseEvent(block) {
    let eventName = "message";
    const data = [];
    block.split(/\r?\n/).forEach((line) => {
      if (line.startsWith("event:")) eventName = line.slice(6).trim();
      if (line.startsWith("data:")) data.push(line.slice(5).replace(/^ /, ""));
    });
    return { eventName, data: data.join("\n") };
  }

  async function consumeStream(response, assistant) {
    if (!response.ok || !response.body) throw new Error("No pude conectar. Inténtalo de nuevo.");
    const reader = response.body.getReader();
    const decoder = new TextDecoder();
    let buffer = "";
    let closed = false;
    let card = null;
    const writer = createTypewriter(assistant.bubble);
    const handleBlock = (block) => {
      if (!block.trim()) return;
      const { eventName, data } = parseEvent(block);
      if (eventName === "token") {
        try { writer.push(JSON.parse(data)); } catch { /* Token ilegible: se omite. */ }
      } else if (eventName === "card") {
        try { card = JSON.parse(data); } catch { /* El texto del chat sigue disponible. */ }
      } else if (eventName === "fin") {
        closed = true;
      } else if (eventName === "error") {
        writer.stop();
        setZap(assistant.row, false);
        assistant.row.remove();
        addMessage("bot error", data || "No pude completar la respuesta. Intenta de nuevo.");
        closed = false;
      }
    };

    while (true) {
      const { value, done } = await reader.read();
      if (done) break;
      buffer += decoder.decode(value, { stream: true });
      const blocks = buffer.split(/\r?\n\r?\n/);
      buffer = blocks.pop() || "";
      blocks.forEach(handleBlock);
    }
    buffer += decoder.decode();
    if (buffer.trim()) handleBlock(buffer);
    // La tarjeta y el cierre esperan a que termine de escribirse el texto.
    await writer.idle();
    assistant.bubble.querySelector(".typing")?.remove();
    setZap(assistant.row, false);
    if (card) addCard(card);
    return closed;
  }

  form.addEventListener("submit", async (event) => {
    event.preventDefault();
    const message = input.value.trim();
    if (!message || input.disabled) return;

    addMessage("user", message);
    input.value = "";
    setBusy(true);
    const assistant = addTypingIndicator();
    try {
      const response = await fetch("/api/chat/stream", {
        method: "POST",
        headers: { "Content-Type": "application/json", Accept: "text/event-stream" },
        body: JSON.stringify({ conversationId, message })
      });
      const ended = await consumeStream(response, assistant);
      setBusy(false);
      if (ended) {
        input.disabled = true;
        sendButton.hidden = true;
        newButton.hidden = false;
      } else {
        input.focus();
      }
    } catch (error) {
      setZap(assistant.row, false);
      assistant.row.remove();
      addMessage("bot error", "No pude conectar. Inténtalo de nuevo.");
      setBusy(false);
      input.focus();
    }
  });

  newButton.addEventListener("click", () => {
    conversationId = crypto.randomUUID();
    sessionStorage.setItem(storageKey, conversationId);
    messages.replaceChildren();
    newButton.hidden = true;
    sendButton.hidden = false;
    input.disabled = false;
    setBusy(false);
    showWelcome();
    input.focus();
  });

  // En móvil el panel ocupa toda la pantalla: se comporta como diálogo modal.
  const mobile = window.matchMedia("(max-width: 700px)");
  let returnFocus = null;

  function openChat(prefill) {
    returnFocus = document.activeElement instanceof HTMLElement ? document.activeElement : launcher;
    chatDialog.hidden = false;
    chatDialog.setAttribute("aria-modal", mobile.matches ? "true" : "false");
    document.body.classList.toggle("chat-abierto", mobile.matches);
    launcher.setAttribute("aria-expanded", "true");
    if (typeof prefill === "string" && !input.disabled) {
      input.value = prefill;
    }
    input.focus();
    const end = input.value.length;
    input.setSelectionRange(end, end);
  }

  launcher.addEventListener("click", () => openChat());

  function closeChat() {
    chatDialog.hidden = true;
    document.body.classList.remove("chat-abierto");
    launcher.setAttribute("aria-expanded", "false");
    (returnFocus && document.contains(returnFocus) && returnFocus !== launcher ? returnFocus : launcher).focus();
  }

  // Botones que abren a Volt con la pregunta escrita (el cliente decide si la envía).
  document.querySelectorAll("[data-ask]").forEach((button) => {
    button.addEventListener("click", () => openChat(button.dataset.ask));
  });


  // Tarjetas: precio, colores y tallas reales desde /api/catalogo. Si falla, no se muestra nada inventado.
  async function loadCatalog() {
    const cards = document.querySelectorAll(".product[data-producto]");
    if (!cards.length) return;
    try {
      const response = await fetch("/api/catalogo", { headers: { Accept: "application/json" } });
      if (!response.ok) return;
      const catalog = await response.json();
      cards.forEach((card) => {
        const item = catalog.find((entry) => entry.producto === card.dataset.producto);
        if (!item) return;
        const fill = (selector, text) => {
          const node = card.querySelector(selector);
          if (node && text) { node.textContent = text; node.hidden = false; }
        };
        fill("[data-precio]", item.precio ? `$${item.precio} MXN` : "");
        fill("[data-colores]", item.colores?.length ? `Colores: ${item.colores.join(", ")}` : "");
        fill("[data-tallas]", item.tallas?.length ? `Tallas con existencia: ${item.tallas.join(", ")}` : "Sin existencias por ahora");
      });
    } catch {
      /* Sin datos reales, las tarjetas solo muestran nombre y descripción. */
    }
  }
  loadCatalog();

  closeButton.addEventListener("click", closeChat);
  chatDialog.addEventListener("keydown", (event) => {
    if (event.key === "Escape") closeChat();
  });

  showWelcome();
})();
