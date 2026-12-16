-- Inteligencia de negocios, fase 5 (DEC-056): seguimiento de recomendaciones y escenarios de simulacion. Dos tablas nuevas, vacias al instalar.
-- No cambia ninguna tabla existente.

-- Recomendaciones del diagnostico por reglas y lo que decidio el administrador
CREATE TABLE IF NOT EXISTS bi_seguimiento (
    id integer primary key autoincrement,
    regla varchar(30) not null,
    clave varchar(60) not null,
    periodo varchar(20) not null,
    maquina_id bigint references maquinas(id) on delete cascade,
    zona_id bigint references zona(id) on delete set null,
    detectada_en varchar(255) not null,
    recomendacion varchar(400) not null,
    valor bigint,
    decision varchar(15) not null default 'PENDIENTE',
    nota varchar(300),
    usuario varchar(50),
    revisada_en timestamp
);

-- Una recomendacion por regla, equipo o zona y periodo evaluado
CREATE UNIQUE INDEX IF NOT EXISTS ux_bi_seguimiento ON bi_seguimiento(regla, clave, periodo);

-- Simulaciones guardadas, separadas del plano oficial. Cambios: maquina_id,x,y separados por punto y coma
CREATE TABLE IF NOT EXISTS escenario (
    id integer primary key autoincrement,
    nombre varchar(100) not null,
    plano_version_id bigint references plano_version(id) on delete set null,
    cambios varchar(4000) not null,
    creado_por varchar(50),
    creado_en timestamp not null,
    nota varchar(300)
)
