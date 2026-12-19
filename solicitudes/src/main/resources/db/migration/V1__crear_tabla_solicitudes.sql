CREATE TABLE solicitudes (
    id                UUID           PRIMARY KEY,
    documento_cliente VARCHAR(20)    NOT NULL,
    codigo_producto   VARCHAR(20)    NOT NULL,
    monto_inicial     NUMERIC(19, 2) NOT NULL,
    moneda            VARCHAR(3)     NOT NULL,
    estado            VARCHAR(10)    NOT NULL,
    motivo_rechazo    VARCHAR(200),
    creada_en         TIMESTAMPTZ    NOT NULL,
    actualizada_en    TIMESTAMPTZ    NOT NULL,
    version           BIGINT         NOT NULL,

    CONSTRAINT ck_solicitudes_monto CHECK (monto_inicial >= 0),
    CONSTRAINT ck_solicitudes_motivo CHECK ((estado = 'RECHAZADA') = (motivo_rechazo IS NOT NULL))
);

-- Un cliente no puede tener dos solicitudes pendientes del mismo producto.
-- El producto va primero para que también sirva al buscar todas las pendientes de un producto.
CREATE UNIQUE INDEX uk_solicitudes_pendiente
    ON solicitudes (codigo_producto, documento_cliente)
    WHERE estado = 'PENDIENTE';

-- Para listar las solicitudes de un cliente.
CREATE INDEX ix_solicitudes_cliente ON solicitudes (documento_cliente, creada_en);
