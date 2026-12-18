-- Calendario (DEC-070): texto y dias de pago editables. Una sola fila; sin fila el programa usa
-- «Día de pagos» el 1 y el 16. No cambia ningun dato existente.
CREATE TABLE IF NOT EXISTS calendario_pago (
    id integer primary key autoincrement,
    texto varchar(60) not null,
    dias varchar(100) not null,
    actualizado_en timestamp
);
