/* VOLTA: three photographed views, not a continuous 3D rotation. */
(() => {
  const reducedMotion = window.matchMedia('(prefers-reduced-motion: reduce)');
  const hoverPointer = window.matchMedia('(hover: hover) and (pointer: fine)');

  document.querySelectorAll('[data-product-gallery]').forEach((gallery) => {
    const frames = [...gallery.querySelectorAll('[data-frame]')];
    const buttons = [...gallery.querySelectorAll('[data-view]')];
    const toggle = gallery.querySelector('[data-gallery-play]');
    const status = gallery.querySelector('[data-gallery-status]');
    const stage = gallery.querySelector('.product-gallery__stage');
    const labels = ['Frente', 'Tres cuartos', 'Espalda'];
    let current = 0;
    let timer = null;
    let mode = null;
    let ready = false;
    let loading = null;
    let request = 0;

    function show(index) {
      current = (index + frames.length) % frames.length;
      frames.forEach((frame, i) => {
        frame.classList.toggle('is-active', i === current);
        frame.setAttribute('aria-hidden', String(i !== current));
      });
      buttons.forEach((button, i) => button.setAttribute('aria-pressed', String(i === current)));
      status.textContent = `0${current + 1} / 03 · ${labels[current]}`;
      gallery.dataset.currentView = String(current);
    }

    function stop() {
      request++;
      window.clearInterval(timer);
      timer = null;
      mode = null;
      gallery.classList.remove('is-playing');
      toggle.setAttribute('aria-pressed', 'false');
      toggle.setAttribute('aria-label', 'Reproducir vistas de ' + gallery.dataset.productGallery);
    }

    // Decode alternatives before switching: keep the front visible on slow connections.
    function prepare() {
      if (ready) return Promise.resolve(true);
      if (loading) return loading;
      loading = Promise.all(frames.map(async (frame) => {
        const image = frame.querySelector('img');
        if (image.dataset.src) {
          image.src = image.dataset.src;
          delete image.dataset.src;
        }
        await image.decode();
      })).then(() => {
        ready = true;
        gallery.removeAttribute('data-load-error');
        return true;
      }).catch(() => {
        gallery.dataset.loadError = 'true';
        status.textContent = 'Vista no disponible. Intenta otra vez.';
        return false;
      }).finally(() => { loading = null; });
      return loading;
    }

    async function play(origin) {
      stop();
      const token = request;
      if (reducedMotion.matches) return;
      if (!await prepare() || token !== request || document.hidden) return;
      mode = origin;
      gallery.classList.add('is-playing');
      toggle.setAttribute('aria-pressed', 'true');
      toggle.setAttribute('aria-label', 'Pausar vistas de ' + gallery.dataset.productGallery);
      timer = window.setInterval(() => show(current + 1), 1200);
    }

    async function select(index) {
      stop();
      const token = request;
      if (index === 0 || await prepare()) {
        if (token === request) show(index);
      }
    }

    stage.addEventListener('pointerenter', (event) => {
      if (event.pointerType === 'mouse' && hoverPointer.matches && !gallery.contains(document.activeElement)) play('hover');
    });
    gallery.addEventListener('pointerleave', () => {
      // Cancel a pending image decode too, before it can start an offscreen loop.
      if (mode === 'hover' || (loading && !mode)) { stop(); show(0); }
    });
    buttons.forEach((button, index) => button.addEventListener('click', () => select(index)));
    toggle.addEventListener('click', () => {
      if (reducedMotion.matches) select(current + 1 >= frames.length ? 0 : current + 1);
      else if (timer !== null) stop();
      else play('manual');
    });
    gallery.addEventListener('focusin', (event) => {
      // Keep the running state until the play/pause button handles its own click.
      if (mode === 'hover' && event.target !== toggle) stop();
    });
    gallery.addEventListener('keydown', (event) => {
      if (event.key === 'Escape') { stop(); show(0); }
      if (event.key === 'ArrowRight' || event.key === 'ArrowLeft') {
        event.preventDefault();
        select((current + (event.key === 'ArrowRight' ? 1 : -1) + frames.length) % frames.length);
      }
    });
    document.addEventListener('visibilitychange', () => { if (document.hidden) stop(); });
    reducedMotion.addEventListener('change', () => { stop(); show(0); });
    if ('IntersectionObserver' in window) {
      new IntersectionObserver(([entry]) => {
        if (!entry.isIntersecting) stop();
      }, { threshold: 0.05 }).observe(gallery);
    }
    show(0);
    gallery.classList.add('is-ready');
  });
})();
