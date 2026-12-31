/*
 * What every page needs: one function that talks to the API, one that builds elements,
 * the bar at the top, messages, and the formats for money and time.
 *
 * Three rules hold in every ui_*.js file:
 *   1. The server decides. A page may hide a button, but it never relies on that.
 *   2. Text from the server is only ever text. Nothing here uses innerHTML,
 *      so an event called <script>alert(1)</script> is just an event with an odd name.
 *   3. No script and no style is written inside an .html file. From Ship it on, a header tells
 *      the browser to refuse such code.
 */

/* ---------- Talking to the API ---------- */

let firstAnswer = null;         // the promise of the page's first /api/me, which also brings the CSRF cookie (Day 10)

/**
 * Calls one route and always answers { ok, status, data }. It never throws, so a page handles an error like any other answer.
 * When ok is false, data is a Problem Details answer: { title, status, detail, code } and sometimes more.
 */
async function callApi(path, { method = 'GET', body, headers = {} } = {}) {
  const request = { method, headers: { Accept: 'application/json', ...headers } };
  if (body instanceof FormData) {
    request.body = body;                                // a file: the browser writes the Content-Type itself
  } else if (method !== 'GET') {
    request.headers['Content-Type'] = 'application/json';
    request.body = JSON.stringify(body ?? {});
  }
  if (method !== 'GET') {
    await firstAnswer;                                  // somebody may press a button before the page has finished loading
    const token = readCookie('XSRF-TOKEN');             // Day 10: Spring Security wants to see this again on every write
    if (token) request.headers['X-XSRF-TOKEN'] = token;
  }
  try {
    const answer = await fetch(path, request);
    const text = await answer.text();
    const data = parseJson(text) ?? { status: answer.status, detail: explainStatus(answer.status) };
    return { ok: answer.ok, status: answer.status, data };
  } catch {
    return { ok: false, status: 0, data: { code: 'NO_ANSWER', detail: 'CatTree didn’t answer. Check your connection and try again.' } };
  }
}

/** Something in front of the app, such as a proxy, may answer without JSON. */
function explainStatus(status) {
  if (status === 413) return 'That’s too much data for one request.';
  if (status === 429) return 'That was too fast. Wait a moment and try again.';
  if (status >= 500) return 'CatTree is having a problem. Try again in a minute.';
  return `The server answered ${status} without an explanation.`;
}

function parseJson(text) {
  try { return JSON.parse(text); } catch { return null; }
}

function readCookie(name) {
  const pair = document.cookie.split('; ').find(cookie => cookie.startsWith(name + '='));
  return pair ? decodeURIComponent(pair.slice(name.length + 1)) : null;
}

/* ---------- Building the page ---------- */

/** el('a', { href: '/home.html', class: 'quiet' }, 'Events') builds <a href="/home.html" class="quiet">Events</a>. */
function el(tag, attributes = {}, ...children) {
  const element = document.createElement(tag);
  for (const [name, value] of Object.entries(attributes)) {
    if (value === null || value === undefined || value === false) continue;
    if (name.startsWith('on')) element.addEventListener(name.slice(2), value);
    else element.setAttribute(name, value === true ? '' : value);
  }
  element.append(...children.flat().filter(child => child !== null && child !== undefined && child !== false));   // append() turns a string into text, never into HTML
  return element;
}

function byId(id) {
  return document.getElementById(id);
}

/** The value of one parameter in the page's address, such as id in /event.html?id=5. */
function fromAddress(name) {
  return new URLSearchParams(location.search).get(name);
}

/** Each page names itself: <body data-page="home">. startPage runs the function that belongs to that name. */
function startPage(pages) {
  const start = pages[document.body.dataset.page];
  if (start) start();
}

/* ---------- Messages ---------- */

/** Shows one line under the bar. kind is 'good', 'bad' or 'info'. A link can offer the next step. */
function showMessage(text, kind = 'info', link = null) {
  const box = byId('message');
  box.className = `message ${kind}`;
  box.setAttribute('role', kind === 'bad' ? 'alert' : 'status');      // a screen reader interrupts for an alert only
  box.replaceChildren(text, link ? el('a', { href: link.href }, link.text) : '');
  box.hidden = false;
  box.scrollIntoView({ block: 'nearest' });
}

function clearMessage() {
  byId('message').hidden = true;
}

/** Shows an answer with ok = false. Somebody who isn't logged in goes to the login page and comes back afterwards. */
function showError(answer) {
  if (answer.data.code === 'NOT_LOGGED_IN') return goToLogin();
  const id = answer.data.errorId ? ` (If you report it, say ${answer.data.errorId}.)` : '';
  showMessage((answer.data.detail ?? 'Something went wrong.') + id, 'bad');
}

/** Puts each validation message beside its field, and moves the cursor to the first one. */
function showFieldErrors(form, answer) {
  clearFieldErrors(form);
  const errors = answer.data.errors ?? [];
  let first = null;
  for (const { field, message } of errors) {
    const input = form.elements[field];
    if (!input) continue;
    const target = input instanceof RadioNodeList ? input[0] : input;
    const id = `error-${field}`;
    target.setAttribute('aria-invalid', 'true');
    target.setAttribute('aria-describedby', id);
    target.closest('.field').append(el('p', { class: 'field-error', id }, message));
    first ??= target;
  }
  if (first) first.focus();
  showMessage(first ? 'Some fields need another look.' : answer.data.detail ?? 'The server refused this input.', 'bad');
}

function clearFieldErrors(form) {
  form.querySelectorAll('.field-error').forEach(error => error.remove());
  form.querySelectorAll('[aria-invalid]').forEach(input => { input.removeAttribute('aria-invalid'); input.removeAttribute('aria-describedby'); });
}

/**
 * Runs work when a form is sent. Every page does this before it waits for anything: a form that nobody listens to yet
 * is sent by the browser itself, and then whatever was typed, a password included, could end up in the page's address.
 */
function onSubmit(form, work) {
  form.addEventListener('submit', event => {
    event.preventDefault();
    whileBusy(event.submitter ?? form.querySelector('button'), work);
  });
}

/** Switches a button off while its request runs. This is a courtesy: a second tab can still send the same request. */
async function whileBusy(button, work) {
  button.disabled = true;
  button.setAttribute('aria-busy', 'true');
  try {
    return await work();
  } finally {
    button.disabled = false;
    button.removeAttribute('aria-busy');
  }
}

/* ---------- Who is here ---------- */

function goToLogin() {
  location.assign('/login.html?next=' + encodeURIComponent(location.pathname + location.search));
}

/**
 * Where to go after the login. Only an address on this site counts, so a link can't send a user to somebody else's page.
 * The browser's own parser decides, and not a pattern: it knows that //evil.example, /\evil.example and a tab between two slashes all lead away.
 */
function nextAddress() {
  const next = fromAddress('next') ?? '/home.html';
  const url = URL.canParse(next, location.origin) ? new URL(next, location.origin) : null;
  return url?.origin === location.origin ? url.href : '/home.html';
}

/** Asks who is logged in, and draws the bar at the top. */
async function loadNav() {
  firstAnswer = callApi('/api/me');
  const { data: me } = await firstAnswer;
  const link = (href, text) => el('a', { href, 'aria-current': location.pathname === href ? 'page' : null }, text);
  const links = [link('/home.html', 'Events')];
  if (me.loggedIn) {
    links.push(link('/tickets.html', 'My tickets'), link('/orders.html', 'Orders'), link('/organizer.html', 'Organize'));
    if (me.role === 'ADMIN') links.push(link('/admin.html', 'Admin'));
  }
  const account = me.loggedIn
    ? [link('/profile.html', me.firstName), el('button', { type: 'button', class: 'link', onclick: logOut }, 'Log out')]
    : [link('/login.html', 'Log in'), link('/register.html', 'Register')];
  byId('nav').replaceChildren(
    el('a', { href: '/home.html', class: 'brand' }, 'CatTree'),
    el('nav', { 'aria-label': 'Main' }, links),
    el('div', { class: 'account' }, account));
  return me;
}

async function logOut() {
  await callApi('/api/logout', { method: 'POST' });
  location.assign('/home.html');
}

/** For pages that make no sense without a login. Answers the user, or null while the browser leaves for the login page. */
async function loadNavForUser() {
  const me = await loadNav();
  if (me.loggedIn) return me;
  goToLogin();
  return null;
}

/* ---------- Money and time ---------- */

/** 2550 cents → "$25.50"; 0 → "Free". */
function money(cents, currency = 'USD') {
  return cents === 0 ? 'Free' : new Intl.NumberFormat('en-US', { style: 'currency', currency }).format(cents / 100);
}

/** An event's time in the event's own time zone, whatever zone the visitor is in: "Tue, Jan 5, 2027, 7:30 PM MST". */
function showTime(instant, timeZone, options = { weekday: 'short', month: 'short', day: 'numeric', year: 'numeric', hour: 'numeric', minute: '2-digit', timeZoneName: 'short' }) {
  return new Intl.DateTimeFormat('en-US', { ...options, timeZone }).format(new Date(instant));
}

/** What a visitor needs to know about the seats, in one short line. */
function seatLine(event) {
  switch (event.saleState) {
    case 'UPCOMING': return 'Not on sale yet';
    case 'SOLD_OUT': return 'Sold out';
    case 'CLOSED': return 'Sales have ended';
    default: return event.seatsLeft === 1 ? '1 seat left' : `${event.seatsLeft.toLocaleString('en-US')} seats left`;
  }
}

/** MUSIC → Music, IN_PERSON → In person. */
function words(name) {
  return (name.charAt(0) + name.slice(1).toLowerCase()).replaceAll('_', ' ');
}

/* ---------- Pages of a list ---------- */

/** Draws "Page 2 of 5" with its two buttons. go(page) loads another page. */
function drawPager(box, { page, totalPages, totalItems }, go) {
  if (totalPages <= 1) return box.replaceChildren();
  box.replaceChildren(
    el('button', { type: 'button', class: 'plain', disabled: page === 0, onclick: () => go(page - 1) }, 'Previous'),
    el('span', {}, `Page ${page + 1} of ${totalPages} (${totalItems.toLocaleString('en-US')} in all)`),
    el('button', { type: 'button', class: 'plain', disabled: page + 1 >= totalPages, onclick: () => go(page + 1) }, 'Next'));
}
