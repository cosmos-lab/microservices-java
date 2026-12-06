-- DEV / LOCAL / TEST ONLY. Not loaded by the default (production) configuration.
-- Username: admin    Password: Admin@12345   (BCrypt, cost 10)
INSERT INTO users (username, email, password_hash, enabled, created_at, updated_at)
VALUES ('admin', 'admin@example.com', '$2a$10$/hXUaWWOGjzclyFPsLC/ke8CsqX5yS3HtJyUiWDh73SutuFgNv1eS',
        TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP);

INSERT INTO user_roles (user_id, role) SELECT id, 'ADMIN' FROM users WHERE username = 'admin';
INSERT INTO user_roles (user_id, role) SELECT id, 'USER' FROM users WHERE username = 'admin';
