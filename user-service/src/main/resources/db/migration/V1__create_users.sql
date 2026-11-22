CREATE TABLE users (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    email VARCHAR(255) NOT NULL UNIQUE,
    password_hash VARCHAR(100) NOT NULL,
    display_name VARCHAR(100) NOT NULL,
    user_type VARCHAR(20) NOT NULL DEFAULT 'NORMAL' CHECK (user_type IN ('NORMAL', 'ADMIN')),
    user_status VARCHAR(20) NOT NULL DEFAULT 'VERIFIED' CHECK (user_status IN ('UNVERIFIED', 'VERIFIED', 'SUSPENDED')),
    base_currency VARCHAR(3) NOT NULL DEFAULT 'USD',
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    last_login_at TIMESTAMPTZ
);
