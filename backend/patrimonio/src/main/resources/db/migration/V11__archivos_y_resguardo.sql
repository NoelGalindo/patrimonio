-- 1) El resguardante de un bien mueble es siempre el titular actual de su área: ya no se captura por bien.
ALTER TABLE bien_mueble DROP COLUMN servidor_publico;
ALTER TABLE bien_mueble DROP COLUMN cargo;

-- 2) Archivos de los bienes: foto de cada mueble y un PDF con la documentación de inmuebles y vehículos.
--    El archivo vive en disco (volumen del servidor); aquí solo sus datos.
CREATE TABLE bien_archivo (
    id               BIGSERIAL PRIMARY KEY,
    tipo_bien        VARCHAR(20)  NOT NULL CHECK (tipo_bien IN ('MUEBLE', 'INMUEBLE', 'VEHICULO')),
    bien_id          BIGINT       NOT NULL,
    categoria        VARCHAR(20)  NOT NULL CHECK (categoria IN ('FOTO', 'DOCUMENTO')),
    nombre_original  VARCHAR(255) NOT NULL,
    content_type     VARCHAR(100) NOT NULL,
    tamano_bytes     BIGINT       NOT NULL,
    sha256           VARCHAR(64)  NOT NULL,
    ruta             VARCHAR(300) NOT NULL UNIQUE,   -- relativa a la carpeta de archivos, la genera el sistema
    subido_por       BIGINT REFERENCES usuario (id),
    subido_en        TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uk_bien_archivo UNIQUE (tipo_bien, bien_id, categoria)
);
