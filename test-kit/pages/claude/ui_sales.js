/* checkout.html, orders.html and tickets.html */

/* ---------- Checkout ---------- */

let sale;                      // the order on this page, as the server last described it
let ticking;                   // the countdown's timer
let attemptKey;                // names one attempt to pay, so that a repeated request can't charge twice (Day 12)

async function initCheckout() {
  onSubmit(byId('pay-form'), pay);
  byId('release').addEventListener('click', () => whileBusy(byId('release'), giveBack));
  document.addEventListener('visibilitychange', () => {                  // a laptop that slept, or a tab that was hidden: ask again how much time is left
    if (!document.hidden && sale?.status === 'HELD') loadSale();
  });
  if (await loadNavForUser()) await loadSale();
}

async function loadSale() {
  const answer = await callApi('/api/sales/' + encodeURIComponent(fromAddress('sale') ?? ''));
  if (answer.data.code === 'NOT_LOGGED_IN') return goToLogin();
  if (answer.status === 404) return explain('Order not found', 'This link doesn’t match an order on your account. Only the account that made an order can open it.', '/home.html', 'Browse events');
  if (!answer.ok) return showError(answer);
  sale = answer.data;
  drawSale();
}

function drawSale() {
  byId('checkout').hidden = false;
  byId('order-number').textContent = sale.orderNumber;
  byId('event-title').textContent = sale.event.title;
  byId('event-where').textContent = sale.event.venueName ?? 'Online, on Zoom';
  byId('event-when').textContent = showTime(sale.event.startsAt, sale.event.timeZone);
  const lines = [[`${sale.quantity} × ${money(sale.unitPriceCents, sale.currency)}`, money(sale.unitPriceCents * sale.quantity, sale.currency)]];
  if (sale.feeCents) lines.push(['Fee', money(sale.feeCents, sale.currency)]);
  lines.push(['Total', money(sale.totalCents, sale.currency)]);
  byId('amounts').replaceChildren(...lines.map(([name, amount]) => el('tr', {}, el('th', { scope: 'row' }, name), el('td', {}, amount))));

  const held = sale.status === 'HELD';
  for (const id of ['time', 'pay-form', 'leave']) byId(id).hidden = !held;
  byId('state').hidden = held;
  byId('state').className = `status ${sale.status.toLowerCase()}`;
  byId('state').textContent = words(sale.status);
  byId('cards').hidden = sale.totalCents === 0;
  byId('pay').textContent = sale.totalCents === 0 ? 'Confirm your seats' : `Pay ${money(sale.totalCents, sale.currency)}`;
  clearInterval(ticking);
  explainStatusOf(sale);
  if (held) startCountdown();
}

/** The server says how many seconds are left. The visitor's clock may be wrong, so it only measures how much time has gone by since then. */
function startCountdown() {
  const loadedAt = performance.now();
  const draw = () => {
    const left = Math.max(0, Math.ceil(sale.secondsLeft - (performance.now() - loadedAt) / 1000));
    byId('left').textContent = `${Math.floor(left / 60)}:${String(left % 60).padStart(2, '0')}`;
    byId('bar').value = left;
    return left;
  };
  byId('bar').max = Math.max(300, sale.secondsLeft);
  if (draw() === 0) {                                                    // the time is up, but the sweeper hasn't come by yet
    byId('pay-form').hidden = byId('leave').hidden = true;
    explain('Time’s up', 'One moment, the seats are going back on sale.');
    ticking = setTimeout(loadSale, 3000);
    return;
  }
  ticking = setInterval(() => {
    if (draw() > 0) return;
    clearInterval(ticking);
    loadSale();                                                          // the server decides whether the hold is really over
  }, 1000);
}

/** One heading, one sentence and one next step for each state of an order. */
function explainStatusOf({ status, quantity, event }) {
  const [seat, it, is] = quantity === 1 ? ['seat', 'It', 'is'] : ['seats', 'They', 'are'];
  const back = [`/event.html?id=${event.id}`, 'Back to the event'];
  switch (status) {
    case 'HELD': return explain(`Your ${seat} ${is} held`);
    case 'CONFIRMED': return explain(quantity === 1 ? 'This seat is yours' : 'These seats are yours', 'This order is paid, and your tickets are ready.', '/tickets.html', 'Go to my tickets');
    case 'EXPIRED': return explain('Your hold expired', `The ${seat} went back on sale at 0:00, and you weren’t charged. If there are still some left, you can hold again.`, ...back);
    case 'RELEASED': return explain(`You released ${quantity === 1 ? 'this seat' : 'these seats'}`, `${it} ${is} back on sale for someone else, and you weren’t charged.`, ...back);
    case 'REFUNDED': return explain('This order was refunded', 'The event was cancelled, and your money is on its way back.', '/home.html', 'Browse events');
    default: return explain(`This order is ${words(status).toLowerCase()}`, '', ...back);
  }
}

function explain(heading, text = '', href = null, link = '') {
  byId('heading').textContent = heading;
  byId('explain').textContent = text;
  byId('explain').hidden = !text;
  byId('next').hidden = !href;
  byId('next').replaceChildren(href ? el('a', { class: 'button', href }, link) : '');
}

async function pay() {
  clearMessage();
  attemptKey ??= newKey();
  const paymentToken = sale.totalCents === 0 ? 'tok_ok' : new FormData(byId('pay-form')).get('card');
  const answer = await callApi(`/api/sales/${sale.id}/confirm`, { method: 'POST', body: { paymentToken }, headers: { 'Idempotency-Key': attemptKey } });
  if (answer.ok || answer.data.code === 'ALREADY_CONFIRMED') return location.assign('/tickets.html');
  if (answer.status === 0 || answer.status >= 500) {                     // nobody knows whether it went through: keep the key, so that a second try is the same attempt
    return showMessage(answer.data.detail + ' You can press the button again. You won’t be charged twice.', 'bad');
  }
  attemptKey = null;                                                     // a clear no: the next try is a new attempt
  if (answer.data.code === 'HOLD_EXPIRED') return loadSale();
  showError(answer);
}

async function giveBack() {
  const answer = await callApi(`/api/sales/${sale.id}/release`, { method: 'POST' });
  if (!answer.ok) return showError(answer);
  clearMessage();
  await loadSale();
}

/** crypto.randomUUID() exists only on https:// and on localhost, so a phone that opens http://192.168.… needs another way. */
function newKey() {
  return crypto.randomUUID ? crypto.randomUUID() : [...crypto.getRandomValues(new Uint8Array(16))].map(byte => byte.toString(16).padStart(2, '0')).join('');
}

/* ---------- Orders ---------- */

async function initOrders() {
  if (await loadNavForUser()) showOrders(0);
}

async function showOrders(page) {
  const answer = await callApi(`/api/me/sales?page=${page}`);
  if (!answer.ok) return showError(answer);
  byId('nothing').hidden = answer.data.totalItems > 0;
  byId('orders').replaceChildren(...answer.data.items.map(orderRow));
  drawPager(byId('pager'), answer.data, showOrders);
}

function orderRow(order) {
  const next = order.status === 'HELD' ? el('a', { class: 'button', href: `/checkout.html?sale=${order.id}` }, 'Continue')
    : order.status === 'CONFIRMED' ? el('a', { class: 'button plain', href: '/tickets.html' }, 'Tickets') : null;
  return el('li', { class: 'row' },
    el('div', {},
      el('strong', {}, order.event.title),
      el('p', {}, `${order.quantity} ${order.quantity === 1 ? 'seat' : 'seats'} · ${money(order.totalCents, order.currency)} · ${showTime(order.event.startsAt, order.event.timeZone)}`),
      el('p', { class: 'hint' }, order.orderNumber)),
    el('span', { class: `status ${order.status.toLowerCase()}` }, words(order.status)), next);
}

/* ---------- Tickets ---------- */

async function initTickets() {
  if (!await loadNavForUser()) return;
  const answer = await callApi('/api/me/tickets');
  if (!answer.ok) return showError(answer);
  byId('nothing').hidden = answer.data.length > 0;
  byId('tickets').replaceChildren(...answer.data.map(ticketStub));
}

function ticketStub(ticket) {
  const online = ticket.venueName === null;
  const join = el('button', { type: 'button', onclick: () => whileBusy(join, () => joinMeeting(ticket.code)) }, 'Join the meeting');
  return el('li', { class: `ticket ${ticket.status.toLowerCase()}` },
    el('div', { class: 'about' },
      el('strong', {}, ticket.eventTitle),
      el('p', {}, ticket.venueName ?? 'Online, on Zoom'),
      el('p', {}, showTime(ticket.startsAt, ticket.timeZone)),
      el('span', { class: `status ${ticket.status.toLowerCase()}` }, ticket.status === 'USED' && !online ? 'Used at the door' : words(ticket.status))),
    el('div', { class: 'stub' },
      online ? join : el('img', { src: `/api/tickets/${ticket.code}/qr.png`, alt: `QR code of ticket ${ticket.code}`, width: 160, height: 160, loading: 'lazy' }),
      el('span', { class: 'code' }, ticket.code.match(/.{1,4}/g).join(' '))));
}

async function joinMeeting(code) {
  const answer = await callApi(`/api/tickets/${code}/join`, { method: 'POST' });
  if (answer.ok) return location.assign(answer.data.joinUrl);
  if (answer.data.code === 'TOO_EARLY' && answer.data.opensAt) {
    return showMessage(`The meeting opens on ${new Intl.DateTimeFormat('en-US', { dateStyle: 'medium', timeStyle: 'short' }).format(new Date(answer.data.opensAt))}, your time.`, 'info');
  }
  showError(answer);
}

startPage({ checkout: initCheckout, orders: initOrders, tickets: initTickets });
