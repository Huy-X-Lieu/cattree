-- 5,000 made-up students for the load tests. Their password is "student12345".
-- The hash was made with BCrypt strength 4, not 10: a login then costs 1 ms and not 100 ms,
-- so the test measures the registration and not the login. Never do this for real people.
SET SESSION cte_max_recursion_depth = 100000;
INSERT INTO users (email, password_hash, first_name, last_name, role, status, email_verified_at, created_at, updated_at)
WITH RECURSIVE n (i) AS (SELECT 1 UNION ALL SELECT i + 1 FROM n WHERE i < 5000)
SELECT CONCAT('student', i, '@campus.test'), '$2a$04$LzQ4oWDsHdQsg544ngl8YugjDXBOlg2kUzQrVZJqo4CJFABNzUQBm', 'Student', CONCAT('No', i), 'USER', 'ACTIVE', UTC_TIMESTAMP(6), UTC_TIMESTAMP(6), UTC_TIMESTAMP(6) FROM n;
