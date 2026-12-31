/* door.html: checks tickets in, by hand or with the camera */

async function initDoor() {
  const form = byId('scan-form');
  form.addEventListener('submit', event => {                             // not onSubmit: the next ticket may come before the answer to this one
    event.preventDefault();
    const code = form.elements.code.value;
    form.reset();
    form.elements.code.focus();
    checkIn(code);
  });
  if (!await loadNavForUser()) return;
  if ('BarcodeDetector' in window && navigator.mediaDevices) {            // Chrome on Android and on a Mac; other browsers type the code
    byId('camera').hidden = false;
    byId('camera').addEventListener('click', startCamera);
  }
}

async function checkIn(typed) {
  const code = typed.replace(/[^0-9A-Za-z]/g, '').toUpperCase();          // people type the spaces that the ticket shows
  if (!code) return;
  const answer = await callApi(`/api/organizer/tickets/${code}/check-in`, { method: 'POST' });
  if (answer.data.code === 'NOT_LOGGED_IN') return goToLogin();
  const [kind, line, more] = answer.ok
    ? ['good', `Welcome, ${answer.data.holderName}`, answer.data.eventTitle]
    : ['bad', { ALREADY_USED: 'Already used', TICKET_VOID: 'Not valid any more', TICKET_NOT_FOUND: 'Unknown ticket' }[answer.data.code] ?? 'Please try again', answer.data.detail];
  const box = byId('result');
  box.className = `result ${kind}`;
  box.replaceChildren(el('strong', {}, line), el('p', {}, more));
  byId('log').prepend(el('li', {}, `${new Date().toLocaleTimeString('en-US')} · ${code.match(/.{1,4}/g).join(' ')} · ${line}`));
}

/** Looks at the camera's picture four times a second. The same code counts again only after another one was seen, or after five seconds. */
async function startCamera() {
  const video = byId('video');
  try {
    video.srcObject = await navigator.mediaDevices.getUserMedia({ video: { facingMode: 'environment' } });
  } catch {
    return showMessage('The browser didn’t give CatTree the camera. You can still type the codes.', 'bad');
  }
  video.hidden = false;
  byId('camera').hidden = true;
  await video.play();
  const detector = new BarcodeDetector({ formats: ['qr_code'] });
  let last = { code: '', at: 0 };
  setInterval(async () => {
    const [found] = await detector.detect(video).catch(() => []);
    if (!found || (found.rawValue === last.code && Date.now() - last.at < 5000)) return;
    last = { code: found.rawValue, at: Date.now() };
    checkIn(found.rawValue);
  }, 250);
}

startPage({ door: initDoor });
