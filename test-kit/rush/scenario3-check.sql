-- After the run, both lines must say 0.
SELECT 'rooms booked twice at the same time' AS rule_that_must_hold, COUNT(*) AS broken FROM room_bookings a JOIN room_bookings b ON a.venue_id = b.venue_id AND a.id < b.id AND a.starts_at < b.ends_at AND b.starts_at < a.ends_at WHERE a.status = 'BOOKED' AND b.status = 'BOOKED'
UNION ALL SELECT 'people with two study rooms on one day', COUNT(*) FROM (SELECT user_id, local_day FROM room_bookings WHERE status = 'BOOKED' AND event_id IS NULL GROUP BY user_id, local_day HAVING COUNT(*) > 1) x;
