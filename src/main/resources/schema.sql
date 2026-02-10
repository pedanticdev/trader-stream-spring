-- Create Assets table (uppercase for PostgreSQL compatibility)
CREATE TABLE IF NOT EXISTS ASSETS (
    SYMBOL VARCHAR(255) PRIMARY KEY,
    PRICE DECIMAL(19, 4) NOT NULL,
    VERSION BIGINT NOT NULL
);

-- Create Portfolios table (uppercase for PostgreSQL compatibility)
CREATE TABLE IF NOT EXISTS PORTFOLIOS (
    ID BIGSERIAL PRIMARY KEY,
    USER_ID BIGINT NOT NULL,
    ASSET_SYMBOL VARCHAR(255) NOT NULL,
    QUANTITY DECIMAL(19, 4) NOT NULL
);

-- Create index on user_id for faster lookups
CREATE INDEX IF NOT EXISTS idx_portfolios_user_id ON PORTFOLIOS(USER_ID);
