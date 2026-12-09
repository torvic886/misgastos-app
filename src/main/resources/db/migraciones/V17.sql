-- Historial de comprobantes de nomina y de sus exportaciones a PDF, sin montos ni datos del casino
-- Un comprobante por empleado y quincena con su consecutivo anual, cada exportacion queda en una fila y nada se borra
CREATE TABLE IF NOT EXISTS comprobante_nomina (
    id integer primary key autoincrement,
    empleado_id integer not null,
    anio integer not null,
    mes integer not null,
    quincena integer not null,
    consecutivo integer not null,
    unique (empleado_id, anio, mes, quincena),
    unique (anio, consecutivo),
    foreign key (empleado_id) references empleado(id)
);

CREATE TABLE IF NOT EXISTS exportacion_recibo (
    id integer primary key autoincrement,
    comprobante_id integer not null,
    exportado_en varchar(255) not null,
    usuario_id integer not null,
    carpeta varchar(300),
    foreign key (comprobante_id) references comprobante_nomina(id)
);