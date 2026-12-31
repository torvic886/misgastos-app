-- Valores de la liquidacion mensual de maquinas (DEC-114). Cada valor sirve desde el dia 1 de su mes hasta
-- que haya otro; los meses anteriores conservan el suyo. Se cambian en Maquinas > Parametros.
CREATE TABLE IF NOT EXISTS parametro_liquidacion (
    id integer primary key autoincrement,
    clave varchar(30) not null,
    valor NUMERIC(14,2) not null,
    desde varchar(255) not null,
    unique (clave, desde)
);
INSERT OR IGNORE INTO parametro_liquidacion (clave, valor, desde) VALUES
    ('PORCENTAJE', 12, '2026-01-01'),
    ('COLJUEGOS', 1, '2026-01-01'),
    ('RETENCION', 3, '2026-01-01'),
    ('IVA', 189236, '2026-12-01'),
    ('ONLINE', 910188, '2026-12-01'),
    ('GASTOS_ADMINISTRATIVOS', 1339000, '2026-12-01');
