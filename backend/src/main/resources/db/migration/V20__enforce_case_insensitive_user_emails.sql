CREATE UNIQUE INDEX users_email_lower_uk
    ON users (lower(email));
