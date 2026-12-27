-- After the run, every line must say 0. Replace 30 with your event.
SET @event = 30;
SELECT 'places that vanished or were given twice' AS rule_that_must_hold, e.capacity - e.seats_left - (SELECT COALESCE(SUM(quantity), 0) FROM sales WHERE event_id = e.id AND status IN ('HELD', 'PAYING', 'CONFIRMED')) AS broken FROM events e WHERE e.id = @event
UNION ALL SELECT 'people with two places', COUNT(*) FROM (SELECT user_id FROM sales WHERE event_id = @event AND status = 'CONFIRMED' GROUP BY user_id HAVING COUNT(*) > 1) x
UNION ALL SELECT 'people who are in and in line', COUNT(*) FROM waitlist w JOIN sales s ON s.event_id = w.event_id AND s.user_id = w.user_id AND s.status = 'CONFIRMED' WHERE w.event_id = @event AND w.status = 'WAITING'
UNION ALL SELECT 'free places while somebody waits', IF(e.seats_left > 0 AND EXISTS (SELECT 1 FROM waitlist WHERE event_id = e.id AND status = 'WAITING'), e.seats_left, 0) FROM events e WHERE e.id = @event
UNION ALL SELECT 'places without a ticket, or tickets without a place', ABS((SELECT COALESCE(SUM(quantity), 0) FROM sales WHERE event_id = @event AND status = 'CONFIRMED') - (SELECT COUNT(*) FROM tickets WHERE event_id = @event AND status IN ('VALID', 'USED')));
