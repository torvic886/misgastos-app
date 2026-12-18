-- Tareas con avisos, fase 1 (DEC-067): tabla nueva y vacia. No cambia tablas ni datos existentes.
CREATE TABLE IF NOT EXISTS tarea (
    id integer primary key autoincrement,
    titulo varchar(120) not null,
    detalle varchar(1000),
    responsable_id bigint not null references usuarios(id),
    creada_por_id bigint not null references usuarios(id),
    fecha_limite varchar(255) not null,
    hora_limite varchar(5),
    prioridad varchar(10) not null,
    aviso_dias integer not null,
    estado varchar(10) not null,
    hecha_por_id bigint references usuarios(id),
    hecha_en timestamp,
    creada_en timestamp not null
);
CREATE INDEX IF NOT EXISTS ix_tarea_responsable ON tarea(responsable_id, estado, fecha_limite);
CREATE INDEX IF NOT EXISTS ix_tarea_estado ON tarea(estado, fecha_limite);
