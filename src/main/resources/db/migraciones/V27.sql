-- Tareas fijas, fase 2 de Tareas (DEC-068): tabla nueva y tres columnas vacias en tarea.
-- No cambia ningun dato existente.
CREATE TABLE IF NOT EXISTS tarea_fija (
    id integer primary key autoincrement,
    nombre varchar(120) not null,
    detalle varchar(1000),
    frecuencia varchar(10) not null,
    dia integer not null,
    mes integer,
    responsable_id bigint not null references usuarios(id),
    creada_por_id bigint not null references usuarios(id),
    prioridad varchar(10) not null,
    aviso_dias integer not null,
    categoria_id bigint references categorias(id),
    subcategoria_id bigint references subcategorias(id),
    activa boolean not null default 1,
    creada_en timestamp not null
);

-- Cada periodo de una tarea fija es una tarea normal; gasto_id = gasto registrado al hacerla
ALTER TABLE tarea ADD COLUMN tarea_fija_id bigint references tarea_fija(id);
ALTER TABLE tarea ADD COLUMN periodo varchar(12);
ALTER TABLE tarea ADD COLUMN gasto_id bigint references gastos(id);
CREATE UNIQUE INDEX IF NOT EXISTS ux_tarea_fija_periodo ON tarea(tarea_fija_id, periodo) WHERE tarea_fija_id IS NOT NULL;
