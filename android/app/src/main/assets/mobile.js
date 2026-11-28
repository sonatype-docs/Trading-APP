(() => {
 // Always ensure all drawing & strategy layers default to enabled
 try {
  const currentLayers = JSON.parse(localStorage.getItem('btc-layers') || '{}');
  localStorage.setItem(
   'btc-layers',
   JSON.stringify({
    ...currentLayers,
    Tokyo: true,
    Gap: true,
    London: true,
    fibonacci: true,
    zones: true,
    A: true,
    B: true,
    C: true,
    D: true,
    labels: true,
    fills: true,
    drawings: true
   })
  );
 } catch {}

 const nativeClick = HTMLAnchorElement.prototype.click;
 HTMLAnchorElement.prototype.click = function () {
  if (!this.hasAttribute('download') || !window.MobileDownloads) return nativeClick.call(this);
  const name = this.download || 'download';
  fetch(this.href)
   .then(response => {
    if (!response.ok) throw new Error('Download unavailable');
    return response.blob();
   })
   .then(blob => {
    const reader = new FileReader();
    reader.onload = () => window.MobileDownloads.save(name, String(reader.result).split(',')[1]);
    reader.readAsDataURL(blob);
   })
   .catch(() => alert('Could not prepare the download.'));
 };

 document.addEventListener(
  'click',
  event => {
   const link = event.target.closest('a[download]');
   if (!link || !window.MobileDownloads) return;
   event.preventDefault();
   link.click();
  },
  true
 );
})();

(() => {
 const watch = new MutationObserver(setup);
 watch.observe(document, { childList: true, subtree: true });

 const svg = (path) =>
  '<svg aria-hidden="true" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">' +
  path +
  '</svg>';

 function mountTimeframePicker(bar, select) {
  const trigger = document.createElement('button');
  trigger.type = 'button';
  trigger.className = 'mobile-timeframe';
  trigger.setAttribute('aria-haspopup', 'dialog');
  trigger.setAttribute('aria-controls', 'mobile-timeframes');
  trigger.setAttribute('aria-expanded', 'false');
  trigger.innerHTML = '<span>15m</span>' + svg('<path d="m6 9 6 6 6-6"/>');

  const dialog = document.createElement('dialog');
  dialog.id = 'mobile-timeframes';
  dialog.className = 'mobile-timeframe-sheet';
  dialog.setAttribute('aria-labelledby', 'mobile-timeframe-title');
  dialog.innerHTML =
   '<header><h2 id="mobile-timeframe-title">Select Timeframe</h2><button type="button" class="sheet-close" aria-label="Close">' +
   svg('<path d="m6 6 12 12M18 6 6 18"/>') +
   '</button></header><div class="mobile-timeframe-options"></div>';
  document.body.append(dialog);

  dialog.querySelector('.sheet-close').onclick = () => dialog.close();
  dialog.addEventListener('click', event => {
   if (event.target !== dialog) return;
   const bounds = dialog.getBoundingClientRect();
   if (
    event.clientX < bounds.left ||
    event.clientX > bounds.right ||
    event.clientY < bounds.top ||
    event.clientY > bounds.bottom
   )
    dialog.close();
  });
  dialog.addEventListener('close', () => {
   trigger.setAttribute('aria-expanded', 'false');
  });

  const options = new Map();
  const grid = dialog.querySelector('.mobile-timeframe-options');
  for (const option of select.options) {
   const button = document.createElement('button');
   button.type = 'button';
   button.textContent = option.textContent;
   button.onclick = () => {
    select.value = option.value;
    select.dispatchEvent(new Event('change', { bubbles: true }));
    dialog.close();
   };
   options.set(option.value, button);
   if (option.value === '0') {
    button.className = 'auto-timeframe';
    grid.append(button);
   } else {
    grid.insertBefore(button, grid.querySelector('.auto-timeframe'));
   }
  }

  function syncSelection() {
   const active = select.selectedOptions[0]?.textContent ?? 'Auto';
   trigger.querySelector('span').textContent = active;
   trigger.setAttribute('aria-label', 'Chart timeframe, ' + active);
   for (const [value, button] of options) {
    button.setAttribute('aria-pressed', String(value === select.value));
   }
  }

  window.addEventListener('chart-timeframe', syncSelection);
  trigger.onclick = () => {
   syncSelection();
   dialog.showModal();
   trigger.setAttribute('aria-expanded', 'true');
   options.get(select.value)?.focus({ preventScroll: true });
  };
  syncSelection();

  return { trigger, open: () => trigger.click(), close: () => dialog.close(), sync: syncSelection };
 }

 function mountChartWheel(plot, select, picker) {
  const canvas = plot.querySelector('#chart');
  const surface = document.createElement('div');
  surface.className = 'mobile-chart-wheel-surface';
  surface.hidden = true;

  const wheel = document.createElement('div');
  wheel.className = 'mobile-chart-wheel';
  wheel.setAttribute('role', 'group');
  wheel.setAttribute('aria-label', 'Chart timeframe and quick actions');
  surface.append(wheel);
  plot.append(surface);

  const choices = [
   ['1m', '1'],
   ['3m', '3'],
   ['5m', '5'],
   ['15m', '15'],
   ['30m', '30'],
   ['1H', '60'],
   ['4H', '240'],
   ['1D', '1440'],
   ['Auto', '0'],
   ['More', 'more'],
   ['Layers', 'layers'],
   ['Latest', 'latest']
  ];

  const current = document.createElement('button');
  current.type = 'button';
  current.className = 'mobile-chart-wheel-center';
  current.setAttribute('aria-label', 'Close timeframe dial');
  current.onclick = () => { surface.hidden = true; };
  wheel.append(current);

  const buttons = new Map();
  for (const [index, [label, value]] of choices.entries()) {
   const button = document.createElement('button');
   button.type = 'button';
   button.className = 'mobile-chart-wheel-option';
   if (value === 'layers') button.classList.add('opt-layers');
   if (value === 'latest') button.classList.add('opt-latest');
   if (value === 'more') button.classList.add('opt-more');
   button.textContent = label;

   const angle = index * 30 - 90;
   button.style.setProperty('--angle', angle + 'deg');
   button.style.setProperty('--counter-angle', -angle + 'deg');
   button.setAttribute(
    'aria-label',
    value === 'more'
     ? 'More timeframes'
     : value === 'layers'
     ? 'Chart layers'
     : value === 'latest'
     ? 'Go to latest candle'
     : label + ' timeframe'
   );

   button.onclick = () => {
    surface.hidden = true;
    if (value === 'more') picker.open();
    else if (value === 'layers') document.querySelector('.layers-button')?.click();
    else if (value === 'latest') document.querySelector('#latest')?.click();
    else {
     select.value = value;
     select.dispatchEvent(new Event('change', { bubbles: true }));
    }
   };
   wheel.append(button);
   buttons.set(value, button);
  }

  function sync() {
   const label = select.selectedOptions[0]?.textContent ?? 'Auto';
   current.innerHTML =
    '<span class="wheel-tf-badge">' + label + '</span><span class="wheel-close-pill">✕ CLOSE</span>';
   for (const [value, button] of buttons) {
    button.setAttribute('aria-pressed', String(value === select.value));
   }
  }
  window.addEventListener('chart-timeframe', sync);
  sync();

  surface.onclick = event => {
   if (event.target === surface) surface.hidden = true;
  };

  function openWheel(event) {
   if (!matchMedia('(max-width:900px)').matches) return;
   const plotBox = plot.getBoundingClientRect();
   const radius = 130;
   let x = plotBox.width / 2;
   let y = plotBox.height / 2;

   if (event?.detail) {
    if (event.detail.clientX != null && event.detail.clientY != null) {
     x = event.detail.clientX - plotBox.left;
     y = event.detail.clientY - plotBox.top;
    } else if (event.detail.x != null && event.detail.y != null) {
     x = event.detail.x;
     y = event.detail.y;
    }
   }

   const centerX = Math.max(radius, Math.min(plotBox.width - radius, x));
   const centerY = Math.max(radius, Math.min(plotBox.height - radius, y));
   wheel.style.left = centerX + 'px';
   wheel.style.top = centerY + 'px';
   sync();
   surface.hidden = false;
  }

  // Listen to chart-empty-tap from Vela or canvas
  window.addEventListener('chart-empty-tap', openWheel);
  canvas?.addEventListener('chart-empty-tap', openWheel);
  document.addEventListener('chart-empty-tap', openWheel);

  // Direct window-level touch/pointer tap handler on chart area
  let tapStart = null;
  const INTERACTIVE = new Set(['BUTTON', 'SELECT', 'INPUT', 'A', 'TEXTAREA', 'LABEL', 'SUMMARY']);

  window.addEventListener(
   'pointerdown',
   event => {
    const t = event.target;
    if (
     INTERACTIVE.has(t.tagName) ||
     t.closest(
      'button,select,input,a,[role=button],.mobile-chart-wheel,.mobile-menu,.mobile-timeframe-sheet,.order-board'
     )
    )
     return;
    const p = document.querySelector('.market-plot');
    if (!p || !p.contains(t)) return;
    tapStart = { x: event.clientX, y: event.clientY, time: performance.now() };
   },
   true
  );

  window.addEventListener(
   'pointerup',
   event => {
    if (!tapStart) return;
    const pt = tapStart;
    tapStart = null;
    const dt = performance.now() - pt.time;
    const dist = Math.hypot(event.clientX - pt.x, event.clientY - pt.y);
    if (dist > 28 || dt > 600) return; // Ignore drag/pan/long press
    const surf = document.querySelector('.mobile-chart-wheel-surface');
    if (surf && !surf.hidden) return; // Already visible
    openWheel({ detail: { clientX: event.clientX, clientY: event.clientY } });
   },
   true
  );

  return { close: () => { surface.hidden = true; } };
 }

 function setup() {
  const terminal = document.querySelector('#terminal');
  const desk = document.querySelector('.trading-desk');
  const bar = document.querySelector('.interval-bar');
  const tabs = document.querySelector('.desk-tabs');
  if (!terminal || !desk || !bar || !tabs || document.querySelector('.mobile-menu-button')) return;
  watch.disconnect();

  try {
   if (location.hash.startsWith('#run=')) sessionStorage.setItem('btc-mobile-market-run', location.hash);
  } catch {}

  const panel = document.querySelector('#pine-studio');
  const toggle = panel.querySelector('.report-toggle');

  // Top header Menu Hamburger Button
  const menuButton = document.createElement('button');
  menuButton.type = 'button';
  menuButton.className = 'mobile-menu-button';
  menuButton.setAttribute('aria-label', 'Open workspace navigation');
  menuButton.setAttribute('aria-expanded', 'false');
  menuButton.innerHTML = svg('<line x1="3" y1="12" x2="21" y2="12"/><line x1="3" y1="6" x2="21" y2="6"/><line x1="3" y1="18" x2="21" y2="18"/>');

  // Side Drawer & Backdrop
  const scrim = document.createElement('div');
  scrim.className = 'mobile-scrim';
  scrim.hidden = true;
  terminal.append(scrim);

  const menu = document.createElement('div');
  menu.className = 'mobile-menu';
  menu.hidden = true;

  const closeMenu = () => {
   menu.hidden = true;
   scrim.hidden = true;
   menuButton.setAttribute('aria-expanded', 'false');
  };

  const head = document.createElement('div');
  head.className = 'mobile-menu-head';
  head.innerHTML =
   '<span class="coin" aria-hidden="true">₿</span><span><b>BTCUSDT.PERP</b><small>Apex Institutional Terminal · v1.7</small></span>';
  const dismiss = document.createElement('button');
  dismiss.type = 'button';
  dismiss.textContent = '×';
  dismiss.setAttribute('aria-label', 'Close menu');
  dismiss.onclick = closeMenu;
  head.append(dismiss);
  menu.append(head);

  const workspaceTitle = document.createElement('strong');
  workspaceTitle.textContent = 'Workspace Pages';
  menu.append(workspaceTitle);

  const openStrategy = () => {
   closeMenu();
   if (panel.classList.contains('minimized')) toggle?.click();
  };

  const openMarket = () => {
   closeMenu();
   if (!panel.classList.contains('minimized')) toggle?.click();
  };

  const openJournal = () => {
   closeMenu();
   tabs.querySelector('[aria-pressed="true"]')?.setAttribute('aria-pressed', 'false');
   [...tabs.querySelectorAll('.report-tab')].find(button => button.textContent === 'Journal')?.click();
   panel.classList.remove('minimized');
   document.body.classList.add('journal-expanded');
  };

  const openMenu = () => {
   menu.hidden = false;
   scrim.hidden = false;
   menuButton.setAttribute('aria-expanded', 'true');
  };

  const links = document.querySelectorAll('.desk-pages a');
  for (const link of links) {
   const item = link.cloneNode(true);
   item.querySelector('svg')?.remove();
   const target = new URL(item.href);
   if (target.pathname === '/index.html' && !target.searchParams.has('view')) {
    item.onclick = e => {
     e.preventDefault();
     openMarket();
    };
   }
   menu.append(item);
  }

  const toolsTitle = document.createElement('strong');
  toolsTitle.textContent = 'Quick Terminal Actions';
  menu.append(toolsTitle);

  const addButton = (label, action) => {
   const button = document.createElement('button');
   button.type = 'button';
   button.textContent = label;
   button.onclick = () => {
    closeMenu();
    action();
   };
   menu.append(button);
  };

  addButton('Fit / focus active session', () => document.querySelector('#session-focus')?.click());
  addButton('Toggle Zone Orders table', () => {
   const b = document.querySelector('.order-board');
   if (b) b.open = !b.open;
  });
  addButton('Drawing visibility & layers', () => document.querySelector('.layers-button')?.click());
  addButton('Theme · Dark / Light', () => document.querySelector('.theme-toggle')?.click());
  addButton('Chart settings', () => document.querySelector('.desk-right button[aria-label="Chart settings"]')?.click());
  addButton('Sessions & Fibonacci levels', () => document.querySelector('.desk-right button[aria-label="Sessions & levels"]')?.click());
  addButton('Jump to latest candle', () => document.querySelector('#latest')?.click());

  const volume = document.querySelector('.volume-switch');
  if (volume) menu.append(volume);

  terminal.append(menu);
  menuButton.onclick = () => {
   if (menu.hidden) openMenu();
   else closeMenu();
  };
  scrim.onclick = closeMenu;

  // Segmented View Switcher in Header (CHART | STRAT | JOURN)
  const headerNav = document.createElement('div');
  headerNav.className = 'mobile-header-nav';
  headerNav.innerHTML =
   '<button type="button" class="hdr-nav-btn is-active" data-v="chart">' +
   svg('<path d="M3 3v18h18M7 15l4-4 4 4 5-6"/>') +
   '<span>CHART</span></button>' +
   '<button type="button" class="hdr-nav-btn" data-v="strategy">' +
   svg('<polygon points="13 2 3 14 12 14 11 22 21 10 12 10 13 2"/>') +
   '<span>STRAT</span></button>' +
   '<button type="button" class="hdr-nav-btn" data-v="journal">' +
   svg('<path d="M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8z"/><line x1="16" y1="13" x2="8" y2="13"/>') +
   '<span>JOURN</span></button>';

  const [hChart, hStrat, hJournal] = headerNav.querySelectorAll('.hdr-nav-btn');
  function setActiveHeaderTab(activeBtn) {
   [hChart, hStrat, hJournal].forEach(b => b.classList.remove('is-active'));
   activeBtn?.classList.add('is-active');
  }

  hChart.onclick = () => { setActiveHeaderTab(hChart); openMarket(); };
  hStrat.onclick = () => { setActiveHeaderTab(hStrat); openStrategy(); };
  hJournal.onclick = () => { setActiveHeaderTab(hJournal); openJournal(); };

  // Mount timeframe selector and precision dial
  const timeframeSelect = document.querySelector('#interval');
  const picker = mountTimeframePicker(bar, timeframeSelect);
  const plot = document.querySelector('.market-plot');
  const wheel = mountChartWheel(plot, timeframeSelect, picker);

  // Zone Orders quick toggle button in header
  const ordersToggle = document.createElement('button');
  ordersToggle.type = 'button';
  ordersToggle.className = 'mobile-orders-toggle';
  ordersToggle.title = 'Toggle Zone Orders Table';
  ordersToggle.innerHTML =
   svg('<path d="M9 11l3 3L22 4"/><path d="M21 12v7a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h11"/>') +
   '<span>Orders</span>';
  ordersToggle.onclick = () => {
   const board = document.querySelector('.order-board');
   if (board) {
    if (board.hidden) board.hidden = false;
    board.open = !board.open;
    ordersToggle.classList.toggle('is-active', board.open);
   }
  };

  // Sync button in header
  const sync = document.querySelector('#feed-refresh');
  if (sync) {
   sync.classList.add('mobile-sync');
   sync.innerHTML = svg('<path d="M21.5 2v6h-6M2.5 22v-6h6M2 11.5a10 10 0 0 1 18.8-4.3M22 12.5a10 10 0 0 1-18.8 4.2"/>');
   sync.title = 'Sync new candles';
   sync.setAttribute('aria-label', 'Sync new candles');
   sync.addEventListener('click', () => {
    fetch('/api/sync')
     .then(() => {
      let checks = 0;
      const timer = setInterval(() => {
       document.querySelector('#feed-refresh')?.dispatchEvent(new Event('mobile-refresh'));
       if (++checks >= 15) clearInterval(timer);
      }, 2000);
     })
     .catch(() => {});
   });
  }

  // Tier 1 Container: [ Menu | Instrument | Nav | Timeframe | Orders | Sync ]
  const topTier = document.createElement('div');
  topTier.className = 'mobile-header-container';
  topTier.append(menuButton);

  const instrument = bar.querySelector('.instrument');
  if (instrument) topTier.append(instrument);

  topTier.append(headerNav);
  topTier.append(picker.trigger);
  topTier.append(ordersToggle);
  if (sync) topTier.append(sync);

  // Tier 2: Real-time Apex Telemetry Strip
  const telemetry = document.createElement('div');
  telemetry.className = 'mobile-telemetry';
  telemetry.innerHTML =
   '<span>O: <b id="tel-o">—</b></span> ' +
   '<span>H: <b id="tel-h" class="price-up">—</b></span> ' +
   '<span>L: <b id="tel-l" class="price-dn">—</b></span> ' +
   '<span>C: <b id="tel-c">—</b></span> ' +
   '<span>VOL: <b id="tel-vol">—</b></span>';

  // Preserve all original controls in a hidden container so market.mjs / trading-desk.mjs never fail
  const preservedControls = document.createElement('div');
  preservedControls.className = 'mobile-preserved-controls';
  preservedControls.style.display = 'none';
  preservedControls.setAttribute('aria-hidden', 'true');

  while (bar.firstChild) {
   const child = bar.firstChild;
   if (child === instrument) {
    child.remove();
   } else {
    preservedControls.append(child);
   }
  }

  bar.append(topTier, telemetry, preservedControls);

  // Update telemetry strip when quote updates
  const quote = document.querySelector('#quote');
  function updateTelemetry() {
   const text = quote?.textContent || '';
   // Parse "O 94200.00  H 94450.00  L 93900.00  C 94350.00"
   const match = /O\s+([0-9.,]+)\s+H\s+([0-9.,]+)\s+L\s+([0-9.,]+)\s+C\s+([0-9.,]+)/.exec(text);
   if (match) {
    document.getElementById('tel-o').textContent = match[1];
    document.getElementById('tel-h').textContent = match[2];
    document.getElementById('tel-l').textContent = match[3];
    document.getElementById('tel-c').textContent = match[4];
   }
  }

  const quoteObserver = new MutationObserver(updateTelemetry);
  if (quote) quoteObserver.observe(quote, { childList: true, characterData: true, subtree: true });

  // Quote placement
  const phoneLayout = matchMedia('(max-width:900px)');
  function placeQuote() {
   if (phoneLayout.matches) plot.prepend(quote);
   else {
    picker.close();
    wheel.close();
    plot.before(quote);
   }
   window.dispatchEvent(new Event('chart-preferences'));
  }
  phoneLayout.addEventListener('change', placeQuote);
  placeQuote();

  // Synchronize header nav selection with Strategy panel state
  new MutationObserver(() => {
   const minimized = panel.classList.contains('minimized');
   if (minimized) setActiveHeaderTab(hChart);
   else {
    const isJournal = document.body.classList.contains('journal-expanded');
    setActiveHeaderTab(isJournal ? hJournal : hStrat);
   }
  }).observe(panel, { attributes: true, attributeFilter: ['class'] });

  // Default minimized on initial load
  if (
   !panel.classList.contains('minimized') &&
   new URLSearchParams(location.search).get('panel') !== 'strategy' &&
   new URLSearchParams(location.search).get('view') !== 'journal'
  ) {
   toggle?.click();
  }

  // Ensure drawing/strategy checkboxes are checked
  const zonesEl = document.querySelector('#zones');
  if (zonesEl) zonesEl.checked = true;
  const sessionMarkingsEl = document.querySelector('#session-markings');
  if (sessionMarkingsEl) sessionMarkingsEl.checked = true;
  const pineLayerEl = document.querySelector('#pine-layer');
  if (pineLayerEl) pineLayerEl.checked = true;

  // Keep Zone Orders table cleanly visible and open by default
  const orderBoard = document.querySelector('.order-board');
  if (orderBoard) {
   orderBoard.open = true;
   ordersToggle.classList.add('is-active');
   orderBoard.addEventListener('toggle', () => {
    ordersToggle.classList.toggle('is-active', orderBoard.open);
   });
  }

  // Auto-focus active session on load so strategy zones appear immediately
  function autoFocus() {
   const focusBtn = document.querySelector('#session-focus');
   if (focusBtn && !document.querySelector('#session-tools')?.hidden) {
    focusBtn.click();
   }
  }
  setTimeout(autoFocus, 600);
  setTimeout(autoFocus, 1800);
  setTimeout(autoFocus, 3500);
 }

 window.addEventListener('load', () => {
  if (document.querySelector('#terminal') || document.body.classList.contains('trading-desk')) return;
  const mast = document.querySelector('.mast');
  const nav = mast?.querySelector('nav');
  if (!nav) return;

  const header = document.createElement('header');
  header.className = 'mobile-page-header';

  const button = document.createElement('button');
  button.type = 'button';
  button.className = 'mobile-menu-button';
  button.textContent = '☰';

  const title = document.createElement('span');
  title.textContent = 'BTCUSDT.PERP · Apex Terminal';

  const menu = document.createElement('div');
  menu.className = 'mobile-page-menu';
  menu.hidden = true;

  const links = nav.querySelectorAll('a');
  menu.append(...links);

  button.onclick = () => {
   menu.hidden = !menu.hidden;
  };
  header.append(button, title, menu);
  document.body.prepend(header);
 });
})();
