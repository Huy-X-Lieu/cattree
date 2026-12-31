/* organizer.html, event-form.html and venues.html */

/* ---------- Your events ---------- */

async function initOrganizer() {
  if (!await loadNavForUser()) return;
  byId('status').addEventListener('change', () => showMyEvents(0));
  showMyEvents(0);
}

async function showMyEvents(page) {
  const status = new FormData(byId('status')).get('status');
  const answer = await callApi(`/api/organizer/events?page=${page}${status ? `&status=${status}` : ''}`);
  if (!answer.ok) return showError(answer);
  byId('nothing').hidden = answer.data.totalItems > 0;
  byId('events').replaceChildren(...answer.data.items.map(managedRow));
  drawPager(byId('pager'), answer.data, showMyEvents);
}

/** One event as its organizer sees it. The admin's list uses the same row. */
function managedRow(event) {
  const taken = event.capacity - event.seatsLeft;
  return el('li', { class: 'row' },
    event.posterUrl ? el('img', { class: 'thumb', src: event.posterUrl, alt: '', width: 60, height: 80, loading: 'lazy' }) : el('span', { class: 'thumb' }),
    el('div', {},
      el('strong', {}, event.title),
      el('p', {}, `${showTime(event.startsAt, event.timeZone)} · ${event.venueName ?? 'Online'}`),
      el('p', { class: 'hint' }, `${taken.toLocaleString('en-US')} of ${event.capacity.toLocaleString('en-US')} seats taken · ${money(event.priceCents, event.currency)}`)),
    el('span', { class: `status ${event.status.toLowerCase()}` }, words(event.status)),
    el('a', { class: 'button plain', href: `/event-form.html?id=${event.id}` }, event.status === 'CANCELLED' ? 'Look' : 'Edit'));
}

/* ---------- The event form ---------- */

let editing = null;            // the event as the server last sent it, or null for a new one
let venues = [];

async function initEventForm() {
  const form = byId('event-form');
  onSubmit(form, () => save(form));
  onSubmit(byId('poster-form'), uploadPoster);
  onSubmit(byId('cancel-form'), cancelEvent);
  byId('publish').addEventListener('click', () => whileBusy(byId('publish'), publish));
  form.addEventListener('change', () => showFormat(form));

  if (!await loadNavForUser()) return;
  const mine = await callApi('/api/organizer/venues');
  if (!mine.ok) return showError(mine);
  venues = mine.data;
  form.elements.venueId.append(...venues.map(venue => el('option', { value: venue.id }, `${venue.name} (${venue.capacity.toLocaleString('en-US')})`)));
  form.elements.timeZone.append(...Intl.supportedValuesOf('timeZone').map(zone => el('option', { value: zone }, zone)));
  form.elements.timeZone.value = Intl.DateTimeFormat().resolvedOptions().timeZone;

  const id = fromAddress('id');
  if (id) return loadEditing(id);
  showFormat(form);
  byId('no-venues').hidden = venues.length > 0;
}

async function loadEditing(id) {
  const answer = await callApi('/api/organizer/events/' + encodeURIComponent(id));
  if (!answer.ok) {
    byId('event-form').hidden = true;
    return showMessage(answer.data.detail, 'bad', { href: '/organizer.html', text: 'Your events' });
  }
  editing = answer.data;
  fillEventForm(byId('event-form'));
}

function fillEventForm(form) {
  const field = form.elements;
  for (const name of ['title', 'summary', 'description', 'category', 'organizerName', 'format', 'maxPerOrder', 'capacity']) field[name].value = editing[name];
  field.minAge.value = editing.minAge ?? '';
  field.price.value = (editing.priceCents / 100).toFixed(2);
  field.joinUrl.value = editing.joinUrl ?? '';
  field.timeZone.value = editing.timeZone;
  if (editing.venue) {
    if (!venues.some(venue => venue.id === editing.venue.id)) {           // an admin edits somebody else's event
      venues.push(editing.venue);
      field.venueId.append(el('option', { value: editing.venue.id }, editing.venue.name));
    }
    field.venueId.value = editing.venue.id;
  }
  for (const name of ['doorsOpenAt', 'startsAt', 'endsAt', 'salesStartAt', 'salesEndAt']) field[name].value = toWallClock(editing[name], editing.timeZone);

  byId('heading').textContent = editing.title;
  document.title = `${editing.title} · CatTree`;
  field.format.forEach(radio => { radio.disabled = true; });              // the format never changes
  field.capacity.disabled = editing.version === undefined;                // Phase A ignores the capacity of an edit; Phase B sends a version and changes it safely
  byId('capacity-hint').hidden = editing.version !== undefined;
  byId('after-save').hidden = false;
  byId('poster-fields').hidden = editing.status === 'CANCELLED';
  byId('poster').replaceChildren(editing.posterUrl ? el('img', { src: editing.posterUrl, alt: 'The current poster', width: 150, height: 200 }) : el('p', { class: 'hint' }, 'No poster yet.'));
  byId('state').className = `status ${editing.status.toLowerCase()}`;
  byId('state').textContent = words(editing.status);
  byId('publish').hidden = editing.status !== 'DRAFT';
  byId('see').hidden = editing.status !== 'PUBLISHED';
  byId('see').href = `/event.html?id=${editing.id}`;
  byId('cancel-form').hidden = editing.status === 'CANCELLED';
  byId('save').hidden = editing.status === 'CANCELLED';
  showFormat(form);
}

/** Shows the fields that belong to the chosen format, and the time zone in which the times on this page are meant. */
function showFormat(form) {
  const online = form.elements.format.value === 'ONLINE';
  byId('in-person').hidden = online;
  byId('online').hidden = !online;
  form.elements.venueId.required = !online;
  byId('zone').textContent = zoneOf(form);
}

function zoneOf(form) {
  if (form.elements.format.value === 'ONLINE') return form.elements.timeZone.value;
  return venues.find(venue => String(venue.id) === form.elements.venueId.value)?.timeZone ?? form.elements.timeZone.value;
}

/** The form as the API wants it: times in UTC, numbers as numbers, and only the fields that belong to the format. */
function readEventForm(form) {
  const field = form.elements;
  const zone = zoneOf(form);
  const text = name => field[name].value.trim();
  const number = name => (field[name].value === '' ? null : Number(field[name].value));
  const online = field.format.value === 'ONLINE';
  return {
    title: text('title'), summary: text('summary'), description: text('description'), category: field.category.value, format: field.format.value,
    ...(online ? { timeZone: zone, joinUrl: text('joinUrl') || null } : { venueId: number('venueId') }),
    organizerName: text('organizerName'), minAge: number('minAge'), maxPerOrder: number('maxPerOrder'), price: number('price'), capacity: number('capacity'),
    doorsOpenAt: toInstant(field.doorsOpenAt.value, zone), startsAt: toInstant(field.startsAt.value, zone), endsAt: toInstant(field.endsAt.value, zone),
    salesStartAt: toInstant(field.salesStartAt.value, zone), salesEndAt: toInstant(field.salesEndAt.value, zone),
    ...(editing ? { version: editing.version ?? 0 } : {}),
  };
}

async function save(form) {
  clearMessage();
  const body = readEventForm(form);
  const answer = editing
    ? await callApi(`/api/organizer/events/${editing.id}`, { method: 'PUT', body })
    : await callApi('/api/organizer/events', { method: 'POST', body });
  if (!answer.ok) {
    if (answer.data.code === 'VALIDATION') return showFieldErrors(form, answer);
    if (answer.data.code === 'STALE_VERSION') return showMessage(answer.data.detail, 'bad', { href: location.href, text: 'Load the newest version' });
    return showError(answer);
  }
  clearFieldErrors(form);
  if (!editing) return location.assign(`/event-form.html?id=${answer.data.eventId}`);
  await loadEditing(editing.id);
  showMessage('Saved.', 'good');
}

async function uploadPoster() {
  const answer = await callApi(`/api/organizer/events/${editing.id}/poster`, { method: 'POST', body: new FormData(byId('poster-form')) });
  if (!answer.ok) return showError(answer);
  byId('poster-form').reset();
  await loadEditing(editing.id);
  showMessage('The poster is up.', 'good');
}

async function publish() {
  const answer = await callApi(`/api/organizer/events/${editing.id}/publish`, { method: 'POST' });
  if (!answer.ok) return showError(answer);
  await loadEditing(editing.id);
  showMessage('Published. Everybody can see it now.', 'good', { href: `/event.html?id=${editing.id}`, text: 'See the event' });
}

async function cancelEvent() {
  const answer = await callApi(`/api/organizer/events/${editing.id}/cancel`, { method: 'POST', body: { reason: byId('cancel-form').elements.reason.value } });
  if (!answer.ok) return answer.data.code === 'VALIDATION' ? showFieldErrors(byId('cancel-form'), answer) : showError(answer);
  await loadEditing(editing.id);
  showMessage('The event is cancelled.', 'info');
}

/* ---------- Wall-clock time and instants ---------- */

/** How far a zone's wall clock is ahead of UTC at one moment, in milliseconds: −25,200,000 for Phoenix. */
function offsetAt(moment, timeZone) {
  const parts = new Intl.DateTimeFormat('en-US', { timeZone, hourCycle: 'h23', year: 'numeric', month: 'numeric', day: 'numeric', hour: 'numeric', minute: 'numeric', second: 'numeric' }).formatToParts(moment);
  const part = Object.fromEntries(parts.map(({ type, value }) => [type, Number(value)]));
  return Date.UTC(part.year, part.month - 1, part.day, part.hour, part.minute, part.second) - Math.floor(moment / 1000) * 1000;
}

/** "2027-02-06T19:30" on a clock in Phoenix → "2027-02-07T02:30:00.000Z". The offset depends on the moment, and the moment on the offset, so it looks twice. */
function toInstant(wallClock, timeZone) {
  if (!wallClock) return null;
  const asIfUtc = Date.parse(wallClock + ':00Z');
  let moment = asIfUtc - offsetAt(asIfUtc, timeZone);
  moment = asIfUtc - offsetAt(moment, timeZone);
  return new Date(moment).toISOString();
}

/** The way back, for the fields of the form. */
function toWallClock(instant, timeZone) {
  const moment = Date.parse(instant);
  return new Date(moment + offsetAt(moment, timeZone)).toISOString().slice(0, 16);
}

/* ---------- Venues ---------- */

let changing = null;           // the venue in the form, or null for a new one

async function initVenues() {
  const form = byId('venue-form');
  form.elements.timeZone.append(...Intl.supportedValuesOf('timeZone').map(zone => el('option', { value: zone }, zone)));
  onSubmit(form, () => saveVenue(form));
  byId('new').addEventListener('click', () => fillVenueForm(form, null));
  fillVenueForm(form, null);
  if (await loadNavForUser()) showVenues();
}

async function showVenues() {
  const answer = await callApi('/api/organizer/venues');
  if (!answer.ok) return showError(answer);
  byId('nothing').hidden = answer.data.length > 0;
  byId('venues').replaceChildren(...answer.data.map(venue => el('li', { class: 'row' },
    el('div', {}, el('strong', {}, venue.name), el('p', {}, `${words(venue.kind)} · ${venue.capacity.toLocaleString('en-US')} places`), el('p', { class: 'hint' }, `${venue.addressLine1}, ${venue.city}, ${venue.region}`)),
    el('button', { type: 'button', class: 'plain', onclick: () => fillVenueForm(byId('venue-form'), venue) }, 'Edit'))));
}

function fillVenueForm(form, venue) {
  changing = venue;
  form.reset();
  clearFieldErrors(form);
  form.elements.timeZone.value = venue?.timeZone ?? Intl.DateTimeFormat().resolvedOptions().timeZone;
  if (venue) for (const name of ['name', 'kind', 'capacity', 'addressLine1', 'addressLine2', 'city', 'region', 'postalCode', 'country']) form.elements[name].value = venue[name] ?? '';
  byId('form-heading').textContent = venue ? `Edit ${venue.name}` : 'A new venue';
  byId('new').hidden = !venue;
  if (venue) form.elements.name.focus();
}

async function saveVenue(form) {
  const body = Object.fromEntries([...new FormData(form)].map(([name, value]) => [name, value.trim() === '' ? null : value.trim()]));
  body.capacity = body.capacity === null ? null : Number(body.capacity);
  const answer = changing
    ? await callApi(`/api/organizer/venues/${changing.id}`, { method: 'PUT', body })
    : await callApi('/api/organizer/venues', { method: 'POST', body });
  if (!answer.ok) return answer.data.code === 'VALIDATION' ? showFieldErrors(form, answer) : showError(answer);
  fillVenueForm(form, null);
  await showVenues();
  showMessage('The venue is saved.', 'good');
}

startPage({ organizer: initOrganizer, 'event-form': initEventForm, venues: initVenues });
