CREATE TABLE shipment (
    id UUID PRIMARY KEY,
    quote_id UUID NOT NULL,
    selected_method VARCHAR(16) NOT NULL,
    created_at TIMESTAMP(9) WITH TIME ZONE NOT NULL,
    status VARCHAR(24) NOT NULL CHECK (status IN
        ('CREATED', 'DISPATCHED', 'IN_TRANSIT', 'OUT_FOR_DELIVERY', 'DELIVERED', 'CANCELLED')),
    CONSTRAINT uq_shipment_quote UNIQUE (quote_id),
    CONSTRAINT fk_shipment_quote FOREIGN KEY (quote_id) REFERENCES shipping_quote (id),
    CONSTRAINT fk_shipment_option FOREIGN KEY (quote_id, selected_method)
        REFERENCES shipping_option (quote_id, method)
);

CREATE INDEX ix_shipment_status_created ON shipment (status, created_at DESC, id);
