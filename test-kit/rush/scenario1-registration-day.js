// Scenario 1: registration day. 5,000 students, 300 places, and everybody changes their mind.
// k6 run -e EVENT=30 scenario1-registration-day.js
import http from 'k6/http';
import { check } from 'k6';
import { logIn, as, oneOf } from './people.js';

const BASE = __ENV.BASE || 'http://localhost:8080', EVENT = __ENV.EVENT;
export const options = {
  setupTimeout: '10m',
  summaryTrendStats: ['med', 'p(95)', 'p(99)', 'max'],
  scenarios: { clicks: { executor: 'constant-arrival-rate', rate: Number(__ENV.RATE || 100), timeUnit: '1s', duration: `${__ENV.SECONDS || 120}s`, preAllocatedVUs: 200, maxVUs: 600 } },
  thresholds: { 'http_req_duration{kind:click}': ['p(99)<1000'], 'http_req_failed{kind:click}': ['rate==0'], dropped_iterations: ['count==0'] },
};
export const setup = () => logIn(BASE, Number(__ENV.STUDENTS || 5000));

export default function (people) {
  const params = as(oneOf(people), { kind: 'click' }, [200, 409]), url = `${BASE}/api/events/${EVENT}/registration`;
  const r = Math.random() < 0.6 ? http.put(url, '{}', params) : http.del(url, null, params);
  check(r, { 'an answer the page understands': (x) => x.status === 200 || x.status === 409 });
}
