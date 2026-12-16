-- Plano del casino (inteligencia de negocios, fase 3, DEC-053). Seis tablas nuevas, vacias al instalar.
-- No cambia ninguna tabla existente. Coordenadas en unidades del plano (lienzo de 1000 x 750), sin medidas reales.
-- Las formas se guardan como texto con la lista de puntos x,y separados por punto y coma.

-- Cada version del plano. La vigente es la OFICIAL sin vigente_hasta
CREATE TABLE IF NOT EXISTS plano_version (
    id integer primary key autoincrement,
    nombre varchar(100) not null,
    estado varchar(15) not null default 'OFICIAL',
    vigente_desde varchar(255) not null,
    vigente_hasta varchar(255),
    basada_en_id bigint references plano_version(id) on delete restrict,
    creado_por varchar(50),
    creado_en timestamp not null,
    nota varchar(300)
);

-- Elementos fijos: paredes, oficina, banos, cocina, caja, pasillo, columnas, entrada y ruleta
CREATE TABLE IF NOT EXISTS plano_elemento (
    id integer primary key autoincrement,
    plano_version_id bigint not null references plano_version(id) on delete cascade,
    tipo varchar(20) not null,
    etiqueta varchar(60),
    vertices varchar(4000) not null,
    bloqueado boolean not null default 1
);

-- Identidad estable de cada zona (A, B, C...)
CREATE TABLE IF NOT EXISTS zona (
    id integer primary key autoincrement,
    codigo varchar(10) not null unique,
    nombre varchar(60) not null,
    color varchar(9) not null,
    activa boolean not null default 1
);

-- Forma de cada zona en cada version del plano
CREATE TABLE IF NOT EXISTS zona_geometria (
    id integer primary key autoincrement,
    zona_id bigint not null references zona(id) on delete restrict,
    plano_version_id bigint not null references plano_version(id) on delete cascade,
    vertices varchar(4000) not null,
    capacidad integer,
    unique (zona_id, plano_version_id)
);

-- Donde estaba cada maquina y desde cuando. Una sola ubicacion vigente por maquina en cada version
CREATE TABLE IF NOT EXISTS ubicacion_maquina (
    id integer primary key autoincrement,
    maquina_id bigint not null references maquinas(id) on delete restrict,
    plano_version_id bigint not null references plano_version(id) on delete cascade,
    zona_id bigint references zona(id) on delete restrict,
    x float not null,
    y float not null,
    rotacion float not null default 0,
    ancho float not null,
    alto float not null,
    vigente_desde varchar(255) not null,
    vigente_hasta varchar(255)
);
CREATE UNIQUE INDEX IF NOT EXISTS ux_ubicacion_vigente ON ubicacion_maquina (maquina_id, plano_version_id) WHERE vigente_hasta IS NULL;

-- Registro de traslados (se usa desde la parte 3b): antes y despues, quien, por que y la lectura si la hubo
CREATE TABLE IF NOT EXISTS traslado_maquina (
    id integer primary key autoincrement,
    maquina_id bigint not null references maquinas(id) on delete restrict,
    fecha varchar(255) not null,
    usuario varchar(50),
    motivo varchar(200) not null,
    zona_antes_id bigint references zona(id) on delete restrict,
    zona_despues_id bigint references zona(id) on delete restrict,
    x_antes float,
    y_antes float,
    x_despues float,
    y_despues float,
    lectura_id bigint references lecturas(id) on delete set null,
    registrado_en timestamp not null
);
CREATE INDEX IF NOT EXISTS ix_traslado_maquina_fecha ON traslado_maquina (maquina_id, fecha)
