-- Student accounts for authentication (Person 2).
-- Coordinate with the schema owner (Person 1) before renumbering or changing this file;
-- once a migration has run on a shared database, add a new migration instead of editing it.
CREATE TABLE users (
    id            CHAR(36)     NOT NULL,
    email         VARCHAR(254) NOT NULL,
    password_hash VARCHAR(100) NOT NULL,
    created_at    TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    CONSTRAINT uq_users_email UNIQUE (email)
);
