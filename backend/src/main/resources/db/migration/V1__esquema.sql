CREATE TABLE afiliado (
    id             VARCHAR(20)  PRIMARY KEY,
    tipo_documento VARCHAR(5)   NOT NULL,
    numero_documento VARCHAR(20) NOT NULL,
    nombre         VARCHAR(150) NOT NULL,
    plan           VARCHAR(20)  NOT NULL,
    estado         VARCHAR(20)  NOT NULL,
    fecha_ingreso  DATE         NOT NULL,
    CONSTRAINT uq_afiliado_documento UNIQUE (tipo_documento, numero_documento),
    CONSTRAINT ck_afiliado_estado CHECK (estado IN ('ACTIVO', 'EN_MORA', 'RETIRADO'))
);

CREATE SEQUENCE autorizacion_seq START WITH 771208 INCREMENT BY 1;

CREATE TABLE autorizacion (
    id                     BIGINT        PRIMARY KEY,
    afiliado_id            VARCHAR(20)   NOT NULL REFERENCES afiliado (id),
    fecha_solicitud        TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    cups                   VARCHAR(10)   NOT NULL,
    codigo_diagnostico     VARCHAR(6)    NOT NULL,
    fecha_programada       DATE          NOT NULL,
    valor_estimado         BIGINT        NOT NULL,
    observaciones          VARCHAR(500),
    estado                 VARCHAR(25)   NOT NULL,
    motivo                 VARCHAR(300),
    vigente_hasta          DATE,
    auditoria_posterior    BOOLEAN       NOT NULL DEFAULT FALSE,
    clave_idempotencia     VARCHAR(64),
    huella_solicitud       VARCHAR(64),
    CONSTRAINT ck_autorizacion_estado CHECK (estado IN ('APROBADA', 'RECHAZADA', 'PENDIENTE_AUDITORIA')),
    CONSTRAINT ck_autorizacion_valor CHECK (valor_estimado > 0 AND valor_estimado <= 500000000)
);

-- Historial por afiliado, del más reciente al más antiguo, con desempate estable para la paginación por cursor.
CREATE INDEX ix_autorizacion_afiliado_fecha ON autorizacion (afiliado_id, fecha_solicitud DESC, id DESC);

-- Idempotencia: una misma solicitud (clave generada por el cliente) solo se registra una vez.
-- NO es única por afiliado + cups: la hemodiálisis se autoriza tres veces por semana (ver INCIDENTE.md).
CREATE UNIQUE INDEX uq_autorizacion_idempotencia ON autorizacion (afiliado_id, clave_idempotencia);
