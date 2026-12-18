-- Calendario (DEC-071): pagos de un solo dia (por ejemplo, una prima), ademas de los de cada mes.
-- Tabla nueva y vacia; no cambia ningun dato existente.
CREATE TABLE IF NOT EXISTS calendario_pago_fecha (
    id integer primary key autoincrement,
    fecha varchar(255) not null,
    creado_en timestamp
);
CREATE UNIQUE INDEX IF NOT EXISTS ux_calendario_pago_fecha ON calendario_pago_fecha(fecha);
