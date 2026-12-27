-- 1,200 guests with one ticket each for event 30. Replace 30 with your event, which must belong to student1 and be free of orders.
SET @event = 30;
SET SESSION cte_max_recursion_depth = 10000;
UPDATE events SET capacity = 1200, seats_left = 0 WHERE id = @event;
INSERT INTO sales (order_number, event_id, user_id, status, quantity, unit_price_cents, fee_cents, total_cents, currency, expires_at, confirmed_at, created_at, updated_at)
WITH RECURSIVE n (i) AS (SELECT 1 UNION ALL SELECT i + 1 FROM n WHERE i < 1200)
SELECT CONCAT('CT-', LPAD(CONV(@event * 10000 + i, 10, 36), 8, '0')), @event, u.id, 'CONFIRMED', 1, 0, 0, 0, 'USD', UTC_TIMESTAMP(6), UTC_TIMESTAMP(6), UTC_TIMESTAMP(6), UTC_TIMESTAMP(6)
FROM n JOIN users u ON u.email = CONCAT('student', i, '@campus.test');
-- the code of guest 7 at event 30 is DOOR000300000007
INSERT INTO tickets (code, sale_id, event_id, status, created_at, updated_at)
SELECT CONCAT('DOOR', LPAD(@event, 5, '0'), LPAD(SUBSTRING_INDEX(SUBSTRING(u.email, 8), '@', 1), 7, '0')), s.id, s.event_id, 'VALID', UTC_TIMESTAMP(6), UTC_TIMESTAMP(6)
FROM sales s JOIN users u ON u.id = s.user_id WHERE s.event_id = @event;
