-- Eliminación definitiva de bienes dados de baja (solo ADMINISTRADOR, con justificación).
-- El registro del bien se borra, pero aquí queda constancia: quién, cuándo, por qué y sus datos.
CREATE TABLE bien_eliminado (
    id             BIGSERIAL PRIMARY KEY,
    tipo_bien      VARCHAR(20)  NOT NULL CHECK (tipo_bien IN ('MUEBLE', 'INMUEBLE', 'VEHICULO')),
    bien_id        BIGINT       NOT NULL,           -- id original (su historial sigue en bien_historial)
    identificador  VARCHAR(100),                    -- no. de inventario / expediente
    descripcion    VARCHAR(300),
    area           VARCHAR(200),
    justificacion  TEXT         NOT NULL,
    eliminado_por  BIGINT       NOT NULL REFERENCES usuario (id),
    eliminado_en   TIMESTAMPTZ  NOT NULL DEFAULT now(),
    creado_por     BIGINT REFERENCES usuario (id),
    creado_en      TIMESTAMPTZ
);
CREATE INDEX ix_eliminado_fecha ON bien_eliminado (eliminado_en DESC);

-- Foto de los datos del bien al momento de eliminarlo
CREATE TABLE bien_eliminado_dato (
    eliminado_id  BIGINT      NOT NULL REFERENCES bien_eliminado (id) ON DELETE CASCADE,
    orden         INT         NOT NULL,
    campo         VARCHAR(60) NOT NULL,
    valor         TEXT,
    PRIMARY KEY (eliminado_id, orden)
);
