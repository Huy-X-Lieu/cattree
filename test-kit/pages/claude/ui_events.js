/* home.html and event.html */

/* ---------- The list ---------- */

const CATEGORIES = ['CAREER_FAIR', 'INFO_SESSION', 'WORKSHOP', 'INTERVIEW_PRACTICE', 'NETWORKING', 'HACKATHON', 'TALK', 'MUSIC', 'SPORTS', 'THEATER', 'COMEDY', 'OTHER'];

/** The filters live in the page's address, so that a filtered list can be bookmarked, shared and reached with the Back button. */
async function initHome() {
  await loadNav();
  const form = byId('filters');
  const start = new URLSearchParams(location.search);
  byId('categories').append(...['', ...CATEGORIES].map(category => el('label', { class: 'chip' },
    el('input', { type: 'radio', name: 'category', value: category, checked: (start.get('category') ?? '') === category }), el('span', {}, category ? words(category) : 'All'))));
  form.elements.q.value = start.get('q') ?? '';
  form.elements.city.value = start.get('city') ?? '';
  form.elements.format.value = start.get('format') ?? '';

  form.addEventListener('submit', event => { event.preventDefault(); showEvents(0); });
  form.addEventListener('change', () => showEvents(0));
  showEvents(Number(start.get('page') ?? 0));
}

/** Two quick clicks send two requests, and the first answer may arrive last. Only the newest request may draw. */
let newestList = 0;

async function showEvents(page) {
  const mine = ++newestList;
  const query = new URLSearchParams([...new FormData(byId('filters'))].filter(([, value]) => value !== ''));
  if (page > 0) query.set('page', page);
  history.replaceState(null, '', query.size ? `?${query}` : location.pathname);
  query.set('size', 12);

  const answer = await callApi(`/api/events?${query}`);
  if (mine !== newestList) return;
  if (!answer.ok) return showError(answer);
  clearMessage();
  byId('events').replaceChildren(...answer.data.items.map(eventCard));
  byId('nothing').hidden = answer.data.items.length > 0;
  drawPager(byId('pager'), answer.data, to => { showEvents(to); scrollTo({ top: 0 }); });
}

/** One line of the list: the day, a small poster, what and where, the price, and how many seats are left. */
function eventCard(event) {
  const part = options => showTime(event.startsAt, event.timeZone, options);
  const place = event.venueName ? `${event.venueName}, ${event.city}` : 'Online';
  const time = part({ hour: 'numeric', minute: '2-digit', timeZoneName: event.venueName ? undefined : 'short' });    // a guest at home needs to know whose 7 o’clock it is
  const last = event.saleState === 'ON_SALE' && event.seatsLeft === 1;
  return el('li', { class: 'card' },
    el('a', { href: `/event.html?id=${event.id}` },
      el('span', { class: 'day' }, part({ weekday: 'short' }), el('b', {}, part({ day: 'numeric' })), part({ month: 'short' })),
      event.posterUrl ? el('img', { class: 'thumb', src: event.posterUrl, alt: '', width: 60, height: 80, loading: 'lazy' }) : el('span', { class: 'thumb' }),
      el('span', { class: 'what' }, el('strong', {}, event.title), el('span', { class: 'place' }, `${place}, ${time}`)),
      el('span', { class: 'cost' }, money(event.priceCents, event.currency)),
      el('span', { class: 'seats-left' }, last ? el('span', { class: 'last' }, 'Last seat') : seatLine(event))));
}

/* ---------- One event ---------- */

async function initEvent() {
  const [me, answer] = await Promise.all([loadNav(), callApi('/api/events/' + encodeURIComponent(fromAddress('id') ?? ''))]);
  if (!answer.ok) {
    byId('event').hidden = true;
    return showMessage(answer.data.detail ?? 'This event isn’t here.', 'bad', { href: '/home.html', text: 'See all events' });
  }
  drawEvent(answer.data, me);
}

function drawEvent(event, me) {
  document.title = `${event.title} · CatTree`;
  byId('poster').replaceChildren(event.posterUrl
    ? el('img', { src: event.posterUrl, alt: `Poster of ${event.title}`, width: 900, height: 1200 })
    : el('span', { class: 'no-poster' }, event.title));
  byId('category').textContent = words(event.category);
  byId('title').textContent = event.title;
  byId('summary').textContent = event.summary;
  byId('description').textContent = event.description;
  byId('host').textContent = event.organizerName;

  const clock = { hour: 'numeric', minute: '2-digit' };
  const day = instant => showTime(instant, event.timeZone, { dateStyle: 'short' });
  const ends = day(event.endsAt) === day(event.startsAt) ? clock : undefined;      // a hackathon ends on another day, so its end needs a date
  const facts = [['Starts', showTime(event.startsAt, event.timeZone)], ['Ends', showTime(event.endsAt, event.timeZone, ends)], ['Doors', showTime(event.doorsOpenAt, event.timeZone, clock)]];
  if (event.venue) {
    const { name, addressLine1, addressLine2, city, region, postalCode } = event.venue;
    facts.push(['Where', [name, [addressLine1, addressLine2].filter(Boolean).join(', '), `${city}, ${region} ${postalCode}`].join('\n')]);
  } else {
    facts.push(['Where', 'Online, on Zoom. Your ticket opens the meeting 15 minutes before the start.']);
  }
  if (event.minAge) facts.push(['Age', `${event.minAge} and older`]);
  byId('facts').replaceChildren(...facts.flatMap(([name, value]) => [el('dt', {}, name), el('dd', {}, value)]));
  drawHoldForm(event, me);
}

function drawHoldForm(event, me) {
  const box = byId('hold');
  const price = el('p', { class: 'price' }, el('b', {}, money(event.priceCents, event.currency)), event.priceCents ? ' for each seat, plus a fee' : ' to attend');
  const count = number => number.toLocaleString('en-US');
  const seats = event.saleState === 'ON_SALE'
    ? el('div', {}, el('p', { class: 'seats' }, `${count(event.seatsLeft)} of ${count(event.capacity)} seats left`), el('progress', { max: event.capacity, value: event.seatsLeft, 'aria-hidden': 'true' }))
    : el('p', { class: 'seats closed' }, seatLine(event));
  if (event.saleState === 'UPCOMING') return box.replaceChildren(price, seats, el('p', {}, `Sales open on ${showTime(event.salesStartAt, event.timeZone)}.`));
  if (event.saleState !== 'ON_SALE') return box.replaceChildren(price, seats);
  if (!me.loggedIn) return box.replaceChildren(price, seats, el('button', { type: 'button', class: 'wide', onclick: goToLogin }, 'Log in to hold seats'));

  const most = Math.min(event.maxPerOrder, event.seatsLeft);
  const quantity = el('select', { id: 'quantity' }, Array.from({ length: most }, (_, i) => el('option', { value: i + 1 }, String(i + 1))));
  const button = el('button', { type: 'button', class: 'wide', onclick: () => whileBusy(button, () => hold(event.id, Number(quantity.value))) }, 'Hold these seats');
  box.replaceChildren(price, seats, el('div', { class: 'field' }, el('label', { for: 'quantity' }, 'How many seats?'), quantity), button,
    el('p', { class: 'hint' }, event.priceCents ? 'We keep them for 5 minutes while you pay. Nobody else can take them.' : 'We keep them for 5 minutes while you confirm. Nobody else can take them.'));
}

async function hold(eventId, quantity) {
  const answer = await callApi(`/api/events/${eventId}/hold`, { method: 'POST', body: { quantity } });
  if (answer.ok) return location.assign(`/checkout.html?sale=${answer.data.saleId}`);
  if (answer.data.code === 'ALREADY_HOLDING') {
    return showMessage(answer.data.detail, 'info', { href: `/checkout.html?sale=${answer.data.saleId}`, text: 'Go to your order' });
  }
  showError(answer);
  if (answer.status === 409) refreshSeats(eventId);                       // the page was out of date, so show what is true now
}

async function refreshSeats(eventId) {
  const [me, answer] = await Promise.all([callApi('/api/me'), callApi(`/api/events/${eventId}`)]);
  if (answer.ok) drawHoldForm(answer.data, me.data);
}

startPage({ home: initHome, event: initEvent });
