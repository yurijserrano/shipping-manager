CREATE TABLE shipping_quote (
    id UUID PRIMARY KEY,
    origin VARCHAR(8) NOT NULL CHECK (REGEXP_LIKE(origin, '^[0-9]{8}$')),
    destination VARCHAR(8) NOT NULL CHECK (REGEXP_LIKE(destination, '^[0-9]{8}$')),
    zone VARCHAR(16) NOT NULL CHECK (zone IN ('LOCAL', 'REGIONAL', 'NATIONAL')),
    -- Canonical BigDecimal strings retain arbitrary scale and compact exponents.
    actual_weight_kg VARCHAR NOT NULL CHECK (actual_weight_kg <> ''),
    length_cm VARCHAR NOT NULL CHECK (length_cm <> ''),
    width_cm VARCHAR NOT NULL CHECK (width_cm <> ''),
    height_cm VARCHAR NOT NULL CHECK (height_cm <> ''),
    created_at TIMESTAMP(9) WITH TIME ZONE NOT NULL
);

CREATE TABLE shipping_option (
    quote_id UUID NOT NULL,
    method VARCHAR(16) NOT NULL CHECK (method IN ('ECONOMY', 'STANDARD', 'EXPRESS')),
    price_brl NUMERIC(100000, 2) NOT NULL CHECK (price_brl > 0),
    estimated_business_days INTEGER NOT NULL CHECK (estimated_business_days > 0),
    PRIMARY KEY (quote_id, method),
    CONSTRAINT fk_option_quote FOREIGN KEY (quote_id) REFERENCES shipping_quote (id)
);
