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
  let conversationId = sessionStorage.getItem(storageKey) || crypto.randomUUID();
  sessionStorage.setItem(storageKey, conversationId);

  function scrollToBottom() {
    conversation.scrollTop = conversation.scrollHeight;
  }

  function addMessage(role, text = "") {
    const row = document.createElement("div");
    row.className = `message-row ${role}`;
    if (role === "bot") {
      const avatar = document.createElement("img");
      avatar.className = "message-avatar";
      avatar.src = "/img/avatar-volt.svg";
      avatar.alt = "";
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
    addMessage("bot", "¡Qué onda! Soy Volt ⚡ Puedo revisar tallas, rastrear tu pedido o ayudarte con una devolución. ¿Qué necesitas?");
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
    return message;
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
    if (!response.ok || !response.body) throw new Error("No se pudo conectar con Volt.");
    const reader = response.body.getReader();
    const decoder = new TextDecoder();
    let buffer = "";
    let closed = false;
    const handleBlock = (block) => {
      if (!block.trim()) return;
      const { eventName, data } = parseEvent(block);
      if (eventName === "token") {
        try {
          assistant.bubble.textContent += JSON.parse(data);
        } catch {
          assistant.bubble.textContent += "";
        }
        scrollToBottom();
      } else if (eventName === "card") {
        try { addCard(JSON.parse(data)); } catch { /* El texto del chat sigue disponible. */ }
      } else if (eventName === "fin") {
        closed = true;
      } else if (eventName === "error") {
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
    assistant.bubble.querySelector(".typing")?.remove();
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
      assistant.row.remove();
      addMessage("bot error", error.message || "No pude conectar con Volta. Intenta otra vez.");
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

  launcher.addEventListener("click", () => {
    chatDialog.hidden = false;
    launcher.setAttribute("aria-expanded", "true");
    input.focus();
  });

  function closeChat() {
    chatDialog.hidden = true;
    launcher.setAttribute("aria-expanded", "false");
    launcher.focus();
  }

  closeButton.addEventListener("click", closeChat);
  chatDialog.addEventListener("keydown", (event) => {
    if (event.key === "Escape") closeChat();
  });

  showWelcome();
})();
