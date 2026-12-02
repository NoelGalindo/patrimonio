-- Historial de cambios de los bienes: quién los creó, quién los modificó por última vez y qué cambió.

-- Última persona que modificó cada bien (para los bienes existentes, quien los capturó)
ALTER TABLE bien_mueble   ADD COLUMN actualizado_por BIGINT REFERENCES usuario (id);
ALTER TABLE bien_inmueble ADD COLUMN actualizado_por BIGINT REFERENCES usuario (id);
ALTER TABLE vehiculo      ADD COLUMN actualizado_por BIGINT REFERENCES usuario (id);
UPDATE bien_mueble   SET actualizado_por = creado_por;
UPDATE bien_inmueble SET actualizado_por = creado_por;
UPDATE vehiculo      SET actualizado_por = creado_por;

CREATE TABLE bien_historial (
    id           BIGSERIAL PRIMARY KEY,
    tipo_bien    VARCHAR(20)  NOT NULL CHECK (tipo_bien IN ('MUEBLE', 'INMUEBLE', 'VEHICULO')),
    bien_id      BIGINT       NOT NULL,
    accion       VARCHAR(20)  NOT NULL CHECK (accion IN ('ALTA', 'EDICION', 'BAJA', 'TRASPASO')),
    usuario_id   BIGINT REFERENCES usuario (id),
    fecha        TIMESTAMPTZ  NOT NULL DEFAULT now(),
    descripcion  VARCHAR(300)
);
CREATE INDEX ix_historial_bien ON bien_historial (tipo_bien, bien_id, fecha);

-- Campo por campo de cada edición: valor anterior y nuevo
CREATE TABLE bien_historial_cambio (
    historial_id  BIGINT       NOT NULL REFERENCES bien_historial (id) ON DELETE CASCADE,
    orden         INT          NOT NULL,
    campo         VARCHAR(60)  NOT NULL,
    anterior      TEXT,
    nuevo         TEXT,
    PRIMARY KEY (historial_id, orden)
);

-- Bienes ya capturados: su alta con quien los registró
INSERT INTO bien_historial (tipo_bien, bien_id, accion, usuario_id, fecha, descripcion)
SELECT 'MUEBLE', id, 'ALTA', creado_por, creado_en, 'Alta del bien' FROM bien_mueble;
INSERT INTO bien_historial (tipo_bien, bien_id, accion, usuario_id, fecha, descripcion)
SELECT 'INMUEBLE', id, 'ALTA', creado_por, creado_en, 'Alta del bien' FROM bien_inmueble;
INSERT INTO bien_historial (tipo_bien, bien_id, accion, usuario_id, fecha, descripcion)
SELECT 'VEHICULO', id, 'ALTA', creado_por, creado_en, 'Alta del bien' FROM vehiculo;

-- Traspasos ya autorizados
INSERT INTO bien_historial (tipo_bien, bien_id, accion, usuario_id, fecha, descripcion)
SELECT 'MUEBLE', d.bien_mueble_id, 'TRASPASO', s.resuelto_por_id, s.fecha_resolucion,
       'Traspaso autorizado, folio ' || LPAD(s.folio::text, 3, '0') || '/' || s.anio_folio
           || ': ' || ao.nombre || ' → ' || ad.nombre
FROM solicitud_traspaso_detalle d
JOIN solicitud_traspaso s ON s.id = d.solicitud_id
JOIN area ao ON ao.id = s.area_origen_id
JOIN area ad ON ad.id = s.area_destino_id
WHERE s.estatus = 'AUTORIZADA';

-- Bajas ya hechas (no se registró quién): fecha de la última modificación
INSERT INTO bien_historial (tipo_bien, bien_id, accion, usuario_id, fecha, descripcion)
SELECT 'MUEBLE', id, 'BAJA', NULL, actualizado_en, 'Baja registrada antes del historial' FROM bien_mueble WHERE NOT activo;
INSERT INTO bien_historial (tipo_bien, bien_id, accion, usuario_id, fecha, descripcion)
SELECT 'INMUEBLE', id, 'BAJA', NULL, actualizado_en, 'Baja registrada antes del historial' FROM bien_inmueble WHERE NOT activo;
INSERT INTO bien_historial (tipo_bien, bien_id, accion, usuario_id, fecha, descripcion)
SELECT 'VEHICULO', id, 'BAJA', NULL, actualizado_en, 'Baja registrada antes del historial' FROM vehiculo WHERE NOT activo;
