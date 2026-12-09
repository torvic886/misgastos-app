-- Copia de control del periodo de prueba dentro de la base (firmada como las demás copias).
-- Nace vacía: la llena el programa la primera vez que evalúa la licencia en este equipo.
CREATE TABLE IF NOT EXISTS control_licencia (clave varchar(20) primary key, valor varchar(200) not null);
