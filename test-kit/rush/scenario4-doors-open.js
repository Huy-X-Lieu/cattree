// Scenario 4: the doors open. 1,200 guests, six doors, and one guest in twenty shows a ticket that was already used at another door.
// k6 run -e EVENT=30 scenario4-doors-open.js      (first run scenario4-tickets.sql)
import http from 'k6/http';
import { check } from 'k6';
import exec from 'k6/execution';
import { Counter } from 'k6/metrics';
import { logIn, as } from './people.js';

const BASE = __ENV.BASE || 'http://localhost:8080', EVENT = Number(__ENV.EVENT), GUESTS = 1200;
const admitted = new Counter('admitted'), refused = new Counter('refused');
export const options = {
  summaryTrendStats: ['med', 'p(95)', 'p(99)', 'max'],
  scenarios: { doors: { executor: 'shared-iterations', vus: 6, iterations: GUESTS + 60, maxDuration: '10m' } },
  thresholds: { 'http_req_duration{kind:scan}': ['p(99)<300'], 'http_req_failed{kind:scan}': ['rate==0'], admitted: [`count==${GUESTS}`], refused: ['count==60'] },
};
export const setup = () => logIn(BASE, 1);
const pad = (n, size) => String(n).padStart(size, '0');

export default function (people) {
  const i = exec.scenario.iterationInTest, guest = i < GUESTS ? i + 1 : (i - GUESTS) * 20 + 1;       // the last 60 come a second time
  const r = http.post(`${BASE}/api/organizer/tickets/DOOR${pad(EVENT, 5)}${pad(guest, 7)}/check-in`, '{}', as(people[0], { kind: 'scan' }, [200, 409]));
  if (r.status === 200) admitted.add(1); else if (r.json('code') === 'ALREADY_USED') refused.add(1);
  check(r, { 'yes, or already used': (x) => x.status === 200 || x.status === 409 });
}
