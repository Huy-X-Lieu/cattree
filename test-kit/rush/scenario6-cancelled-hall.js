// Scenario 6: the hall is closed. 1,000 people have a place, 200 wait in line, and the event has to move.
// k6 run -e EVENT=30 scenario6-cancelled-hall.js      (event 30 is free, has 1,000 places and an open waitlist, and belongs to student1)
import http from 'k6/http';
import { check } from 'k6';
import exec from 'k6/execution';
import { Counter } from 'k6/metrics';
import { logIn, as } from './people.js';

const BASE = __ENV.BASE || 'http://localhost:8080', EVENT = __ENV.EVENT, PLACES = 1000, WAITING = 200, RATE = Number(__ENV.RATE || 25);
const kept = new Counter('kept'), givenBack = new Counter('given_back');
export const options = {
  setupTimeout: '10m',
  summaryTrendStats: ['med', 'p(95)', 'p(99)', 'max'],
  scenarios: { answers: { executor: 'constant-arrival-rate', rate: RATE, timeUnit: '1s', duration: `${Math.ceil(PLACES / RATE)}s`, preAllocatedVUs: 100, maxVUs: 400 } },
  thresholds: { 'http_req_duration{kind:answer}': ['p(99)<1000'], 'http_req_failed{kind:answer}': ['rate==0'], dropped_iterations: ['count==0'] },
};
export function setup() {
  const people = logIn(BASE, PLACES + WAITING);
  for (let i = 0; i < people.length; i += 10) http.batch(people.slice(i, i + 10).map((p) => ['PUT', `${BASE}/api/events/${EVENT}/registration`, '{"acceptConflict":true}', as(p, { kind: 'setup' }, [200])]));
  const start = new Date(Date.now() + 40 * 86400000), end = new Date(start.getTime() + 7200000);
  const move = http.post(`${BASE}/api/organizer/events/${EVENT}/move`, JSON.stringify({ startsAt: start.toISOString(), endsAt: end.toISOString() }), as(people[0], { kind: 'move' }, [200]));
  if (move.status !== 200) throw new Error(`the move failed: ${move.status} ${move.body}`);
  console.log(`moved in ${Math.round(move.timings.duration)} ms, people to ask: ${move.json('peopleToAsk')}`);
  return people;
}
export default function (people) {
  const i = exec.scenario.iterationInTest; if (i >= PLACES) return;
  const mine = http.get(`${BASE}/api/me/moves`, as(people[i], { kind: 'look' }, [200])).json(), move = mine.find((m) => String(m.eventId) === String(EVENT));
  if (!move) return;
  const answer = i % 10 < 3 ? 'GIVE_BACK' : 'KEEP';
  const r = http.put(`${BASE}/api/me/moves/${move.moveId}`, JSON.stringify({ answer }), as(people[i], { kind: 'answer' }, [200]));
  if (r.status === 200) (answer === 'KEEP' ? kept : givenBack).add(1);
  check(r, { 'the answer was taken': (x) => x.status === 200 });
}
