// Scenario 3: at midnight, the study rooms for the next day open. 1,000 students want 50 rooms.
// k6 run -e DAY=2027-04-20 scenario3-rooms-at-midnight.js
import http from 'k6/http';
import { check } from 'k6';
import { Counter } from 'k6/metrics';
import { logIn, as, oneOf } from './people.js';

const BASE = __ENV.BASE || 'http://localhost:8080', DAY = __ENV.DAY, CITY = encodeURIComponent(__ENV.CITY || 'Rush City');
const booked = new Counter('booked'), taken = new Counter('taken'), secondRoom = new Counter('second_room');
export const options = {
  setupTimeout: '10m',
  summaryTrendStats: ['med', 'p(95)', 'p(99)', 'max'],
  scenarios: { midnight: { executor: 'constant-arrival-rate', rate: Number(__ENV.RATE || 50), timeUnit: '1s', duration: `${__ENV.SECONDS || 60}s`, preAllocatedVUs: 200, maxVUs: 600 } },
  thresholds: { 'http_req_duration{kind:book}': ['p(99)<1000'], 'http_req_duration{kind:search}': ['p(99)<500'], 'http_req_failed{kind:book}': ['rate==0'], dropped_iterations: ['count==0'] },
};
export const setup = () => logIn(BASE, Number(__ENV.STUDENTS || 1000));

export default function (people) {
  // almost everybody wants the afternoon
  const hour = Math.random() < 0.7 ? 20 + Math.floor(Math.random() * 4) : 15 + Math.floor(Math.random() * 5), from = `${DAY}T${hour}:00:00Z`;
  const found = http.get(`${BASE}/api/rooms?people=${2 + Math.floor(Math.random() * 4)}&from=${from}&minutes=60&city=${CITY}`, { tags: { kind: 'search' } });
  const rooms = found.status === 200 ? found.json() : [];
  if (rooms.length === 0) return;
  const r = http.post(`${BASE}/api/rooms/${oneOf(rooms.slice(0, 5)).id}/bookings`, JSON.stringify({ startsAt: from, minutes: 60 }), as(oneOf(people), { kind: 'book' }, [201, 409]));
  if (r.status === 201) booked.add(1); else if (r.json('code') === 'ROOM_TAKEN') taken.add(1); else if (r.json('code') === 'ONE_ROOM_A_DAY') secondRoom.add(1);
  check(r, { 'booked, or a reason': (x) => x.status === 201 || x.status === 409 });
}
