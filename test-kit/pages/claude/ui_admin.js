/* admin.html: every organizer's events. It borrows managedRow from ui_organizer.js. */

async function initAdmin() {
  const me = await loadNavForUser();
  if (!me) return;
  byId('status').addEventListener('change', () => showAllEvents(0));
  showAllEvents(0);                                                      // no check of me.role here: the server answers 403, and the page shows it
}

async function showAllEvents(page) {
  const status = new FormData(byId('status')).get('status');
  const answer = await callApi(`/api/admin/events?page=${page}${status ? `&status=${status}` : ''}`);
  if (!answer.ok) {
    byId('all').hidden = true;
    return showError(answer);
  }
  byId('nothing').hidden = answer.data.totalItems > 0;
  byId('events').replaceChildren(...answer.data.items.map(managedRow));
  drawPager(byId('pager'), answer.data, showAllEvents);
}

startPage({ admin: initAdmin });
