-- Parametros de nomina con fecha de vigencia: recargos, jornada nocturna y jornada maxima, sin datos del casino
-- El valor de un dia es el de la fila con la fecha_desde mas reciente que no pase de ese dia, la tabla nace vacia
CREATE TABLE IF NOT EXISTS parametro_nomina (
    id integer primary key autoincrement,
    clave varchar(50) not null,
    valor integer not null,
    fecha_desde varchar(255) not null,
    nota varchar(200),
    unique (clave, fecha_desde)
);