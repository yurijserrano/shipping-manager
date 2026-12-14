CREATE TABLE tracking_event (
    -- Internal insertion order breaks ties without adding a domain identifier.
    event_order BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    shipment_id UUID NOT NULL,
    status VARCHAR(24) NOT NULL CHECK (status IN
        ('CREATED', 'DISPATCHED', 'IN_TRANSIT', 'OUT_FOR_DELIVERY', 'DELIVERED', 'CANCELLED')),
    occurred_at TIMESTAMP(9) WITH TIME ZONE NOT NULL,
    CONSTRAINT fk_event_shipment FOREIGN KEY (shipment_id) REFERENCES shipment (id),
    CONSTRAINT uq_event_snapshot UNIQUE (shipment_id, occurred_at, status)
);
