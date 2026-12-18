-- Calendario (DEC-072): notas del dia, que pueden repetirse cada mes o cada anio. Reemplazan los dias
-- de pago de V28 y V29: lo guardado alli se copia como notas y esas tablas quedan sin uso.
-- fecha: el dia de la nota; en las de cada mes cuenta el dia del mes y en las de cada anio el dia y el mes.
CREATE TABLE IF NOT EXISTS nota_calendario (
    id integer primary key autoincrement,
    texto varchar(120) not null,
    fecha varchar(255) not null,
    repeticion varchar(10) not null,
    color varchar(10) not null,
    creada_por_id bigint references usuarios(id),
    creada_en timestamp not null
);
CREATE INDEX IF NOT EXISTS ix_nota_calendario_fecha ON nota_calendario(fecha);

-- Dias de pago de cada mes guardados (V28): una nota de cada mes por dia, con el mismo texto
WITH RECURSIVE n(d) AS (SELECT 1 UNION ALL SELECT d + 1 FROM n WHERE d < 31)
INSERT INTO nota_calendario (texto, fecha, repeticion, color, creada_en)
SELECT p.texto, '2026-01-' || printf('%02d', n.d), 'MES', 'NARANJA', strftime('%Y-%m-%d %H:%M:%f', 'now')
FROM n, (SELECT texto, dias FROM calendario_pago ORDER BY id LIMIT 1) p
WHERE instr(',' || replace(p.dias, ' ', '') || ',', ',' || n.d || ',') > 0;

-- Sin nada guardado, los de siempre: el 1 y el 16
INSERT INTO nota_calendario (texto, fecha, repeticion, color, creada_en)
SELECT 'Día de pagos', '2026-01-01', 'MES', 'NARANJA', strftime('%Y-%m-%d %H:%M:%f', 'now')
WHERE NOT EXISTS (SELECT 1 FROM calendario_pago);
INSERT INTO nota_calendario (texto, fecha, repeticion, color, creada_en)
SELECT 'Día de pagos', '2026-01-16', 'MES', 'NARANJA', strftime('%Y-%m-%d %H:%M:%f', 'now')
WHERE NOT EXISTS (SELECT 1 FROM calendario_pago);

-- Pagos de un solo dia (V29): una nota de solo ese dia
INSERT INTO nota_calendario (texto, fecha, repeticion, color, creada_en)
SELECT COALESCE((SELECT texto FROM calendario_pago ORDER BY id LIMIT 1), 'Día de pagos'), f.fecha, 'UNA', 'NARANJA',
       strftime('%Y-%m-%d %H:%M:%f', 'now')
FROM calendario_pago_fecha f;
