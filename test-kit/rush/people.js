// Logs the invented students in before the clock starts, and hands each one's cookies to the scenario.
import http from 'k6/http';

export function logIn(BASE, count) {
  const people = [];
  for (let from = 1; from <= count; from += 50) {
    const size = Math.min(50, count - from + 1), jars = [];
    const tokens = http.batch(Array.from({ length: size }, () => { const jar = new http.CookieJar(); jars.push(jar); return ['GET', `${BASE}/api/health`, null, { jar }]; }));
    const logins = http.batch(jars.map((jar, i) => {
      const c = tokens[i].cookies['XSRF-TOKEN'];
      return ['POST', `${BASE}/api/login`, JSON.stringify({ email: `student${from + i}@campus.test`, password: 'student12345' }), { jar, headers: { 'Content-Type': 'application/json', 'X-XSRF-TOKEN': c ? c[0].value : '' } }];
    }));
    logins.forEach((r, i) => {
      if (r.status !== 200) throw new Error(`login of student${from + i} failed: ${r.status} ${r.body}`);
      const c = jars[i].cookiesForURL(BASE);
      people.push(Object.entries(c).map(([k, v]) => `${k}=${v[0]}`).join('; ') + '|' + (c['XSRF-TOKEN'] ? c['XSRF-TOKEN'][0] : ''));
    });
  }
  return people;
}

export function as(person, tags, ok) {
  const [cookie, xsrf] = person.split('|');
  return { headers: { Cookie: cookie, 'X-XSRF-TOKEN': xsrf, 'Content-Type': 'application/json' }, tags, responseCallback: http.expectedStatuses(...ok) };
}
export const oneOf = (list) => list[Math.floor(Math.random() * list.length)];
