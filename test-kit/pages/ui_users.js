/* login.html, register.html and profile.html */

/** The fields of a form as one object. An empty optional field becomes null. */
function readForm(form) {
  return Object.fromEntries([...new FormData(form)].map(([name, value]) => [name, value === '' ? null : value]));
}

async function initLogin() {
  const form = byId('login-form');
  onSubmit(form, async () => {
    const answer = await callApi('/api/login', { method: 'POST', body: readForm(form) });
    if (answer.ok) return location.assign(nextAddress());
    if (answer.data.code === 'VALIDATION') return showFieldErrors(form, answer);
    form.elements.password.value = '';
    showError(answer);
    form.elements.password.focus();
  });
  byId('register-link').href = '/register.html' + location.search;       // keeps ?next= on the way
  const me = await loadNav();
  if (me.loggedIn) location.replace(nextAddress());
}

async function initRegister() {
  const form = byId('register-form');
  onSubmit(form, async () => {
    const answer = await callApi('/api/register', { method: 'POST', body: readForm(form) });
    if (answer.ok) return location.assign(nextAddress());                 // register logs you in as well
    if (answer.data.code === 'VALIDATION') return showFieldErrors(form, answer);
    showError(answer);
  });
  byId('login-link').href = '/login.html' + location.search;
  const me = await loadNav();
  if (me.loggedIn) location.replace(nextAddress());
}

async function initProfile() {
  const profile = byId('profile-form');
  onSubmit(profile, async () => {
    const saved = await callApi('/api/me/profile', { method: 'PUT', body: readForm(profile) });
    if (!saved.ok) return saved.data.code === 'VALIDATION' ? showFieldErrors(profile, saved) : showError(saved);
    clearFieldErrors(profile);
    fillProfile(saved.data);
    await loadNav();                                                      // the bar shows the first name
    showMessage('Your profile is saved.', 'good');
  });

  const password = byId('password-form');
  onSubmit(password, async () => {
    const changed = await callApi('/api/me/password', { method: 'POST', body: readForm(password) });
    if (!changed.ok) return changed.data.code === 'VALIDATION' ? showFieldErrors(password, changed) : showError(changed);
    clearFieldErrors(password);
    password.reset();
    showMessage('Your password is changed.', 'good');
  });

  if (!await loadNavForUser()) return;
  const answer = await callApi('/api/me/profile');
  if (answer.ok) fillProfile(answer.data);
  else showError(answer);
}

function fillProfile({ firstName, lastName, email, phone, memberSince }) {
  const form = byId('profile-form');
  form.elements.firstName.value = firstName;
  form.elements.lastName.value = lastName;
  form.elements.phone.value = phone ?? '';
  byId('email').textContent = email;
  byId('member-since').textContent = new Intl.DateTimeFormat('en-US', { dateStyle: 'long' }).format(new Date(memberSince));
}

startPage({ login: initLogin, register: initRegister, profile: initProfile });
