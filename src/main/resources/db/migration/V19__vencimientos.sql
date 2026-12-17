-- ============================================================
-- V19 — Vencimientos: ITV, DNI, carné, seguros, impuestos, garantías, revisiones…
--
-- Fechas que caducan y hay que renovar, distintas de un gasto recurrente: se avisan con
-- `dias_aviso` de antelación y se marcan como HECHO (la app crea el siguiente PENDIENTE con
-- las reglas de fechas, que viven solo en el módulo shared). Seguro e IBI pueden enlazar un gasto
-- anual (`subscription_id`); si se borra ese gasto el vencimiento se queda, sin enlace.
-- `user_id` con ON DELETE CASCADE por si se borra un usuario fuera de UserService.deleteAccount.
--
-- CÓMO REVERTIRLA A MANO (no hay migraciones "down" en Flyway Community):
--   DROP TABLE vencimientos;
--   DELETE FROM flyway_schema_history WHERE version = '19';
-- y desplegar una versión del backend sin la entidad Vencimiento.
-- ============================================================

-- Idempotente: se puede volver a aplicar sobre una BD que ya tenga la tabla.
CREATE TABLE IF NOT EXISTS vencimientos (
    id              BIGSERIAL      PRIMARY KEY,
    user_id         BIGINT         NOT NULL,
    tipo            VARCHAR(20)    NOT NULL,
    nombre          VARCHAR(100)   NOT NULL,
    fecha           DATE           NOT NULL,
    fecha_base      DATE           NULL,
    dias_aviso      INT            NOT NULL,
    importe         NUMERIC(12, 2) NULL,
    nota            VARCHAR(500)   NULL,
    estado          VARCHAR(20)    NOT NULL DEFAULT 'PENDIENTE',
    cada_meses      INT            NULL,
    subscription_id BIGINT         NULL,
    fecha_hecho     DATE           NULL,
    created_at      TIMESTAMPTZ    NOT NULL DEFAULT now(),
    CONSTRAINT fk_vencimientos_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT fk_vencimientos_subscription FOREIGN KEY (subscription_id) REFERENCES subscriptions (id) ON DELETE SET NULL,
    CONSTRAINT chk_vencimientos_tipo CHECK (tipo IN ('ITV_COCHE', 'ITV_MOTO', 'DNI', 'CARNE', 'SEGURO', 'IMPUESTO', 'GARANTIA', 'REVISION', 'OTRO')),
    CONSTRAINT chk_vencimientos_estado CHECK (estado IN ('PENDIENTE', 'HECHO')),
    CONSTRAINT chk_vencimientos_dias_aviso CHECK (dias_aviso BETWEEN 0 AND 365),
    CONSTRAINT chk_vencimientos_cada_meses CHECK (cada_meses IS NULL OR cada_meses BETWEEN 1 AND 1200),
    CONSTRAINT chk_vencimientos_importe CHECK (importe IS NULL OR importe >= 0)
);

CREATE INDEX IF NOT EXISTS idx_vencimientos_user ON vencimientos (user_id);
