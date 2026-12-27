// Scenario 7: a flier goes viral. People open the link, some go on to the event, and a few take a seat.
// k6 run -e CODE=XHSFUNZ5 -e EVENT=13 scenario7-viral-flier.js
import http from 'k6/http';
import { check } from 'k6';

const BASE = __ENV.BASE || 'http://localhost:8080', CODE = __ENV.CODE, EVENT = __ENV.EVENT;
export const options = {
  summaryTrendStats: ['med', 'p(95)', 'p(99)', 'max'],
  scenarios: { crowd: { executor: 'ramping-arrival-rate', startRate: 5, timeUnit: '1s', preAllocatedVUs: 100, maxVUs: 500, stages: [{ target: Number(__ENV.RATE || 150), duration: '20s' }, { target: Number(__ENV.RATE || 150), duration: `${__ENV.SECONDS || 40}s` }] } },
  thresholds: { 'http_req_duration{kind:flier}': ['p(99)<500'], http_req_failed: ['rate==0'], dropped_iterations: ['count==0'] },
};
export default function () {
  const page = http.get(`${BASE}/f/${CODE}`, { tags: { kind: 'flier' } });
  check(page, { 'the page has a headline': (r) => r.status === 200 && r.body.includes('<h1') });
  http.post(`${BASE}/f/${CODE}/view`, null, { tags: { kind: 'view' } });
  if (Math.random() < 0.3) http.get(`${BASE}/api/events/${EVENT}`, { tags: { kind: 'event' } });
}
