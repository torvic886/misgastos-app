-- Inteligencia de negocios, fase 6 (DEC-058): datos nuevos de cada maquina.
-- Columnas nuevas y vacias en maquinas y dos tablas nuevas. No cambia ningun dato existente ni la tabla gastos.

-- Ficha de la maquina: marca, modelo, fabricante, fecha y valor de compra (opcionales)
ALTER TABLE maquinas ADD COLUMN marca varchar(60);
ALTER TABLE maquinas ADD COLUMN modelo varchar(60);
ALTER TABLE maquinas ADD COLUMN fabricante varchar(60);
ALTER TABLE maquinas ADD COLUMN fecha_compra varchar(255);
ALTER TABLE maquinas ADD COLUMN valor_compra numeric(14,2);

-- Gasto cargado a una maquina (repuesto, arreglo). Sin fila = gasto general del casino.
-- Tabla aparte para no tocar gastos (V8 la reconstruye en bases viejas)
CREATE TABLE IF NOT EXISTS gasto_maquina (
    gasto_id bigint primary key references gastos(id) on delete cascade,
    maquina_id bigint not null references maquinas(id) on delete cascade
);
CREATE INDEX IF NOT EXISTS ix_gasto_maquina_maquina ON gasto_maquina(maquina_id);

-- Periodos fuera de servicio (danada, en arreglo). hasta vacio = sigue fuera de servicio
CREATE TABLE IF NOT EXISTS maquina_fuera_servicio (
    id integer primary key autoincrement,
    maquina_id bigint not null references maquinas(id) on delete cascade,
    desde varchar(255) not null,
    hasta varchar(255),
    motivo varchar(200) not null,
    registrado_por varchar(50),
    registrado_en timestamp not null
);
CREATE INDEX IF NOT EXISTS ix_fuera_servicio_maquina ON maquina_fuera_servicio(maquina_id);
