-- Seis columnas que hasta ahora solo creaba Hibernate (ddl-auto=update), sin migracion explicita (DEC-008 paso 1)
-- Donde ya existen, el migrador omite el error de columna duplicada y no cambia nada
ALTER TABLE clientes ADD COLUMN telefono varchar(20);
ALTER TABLE clientes ADD COLUMN etiqueta varchar(20);
ALTER TABLE clientes ADD COLUMN cumpleanos date;
ALTER TABLE empleado ADD COLUMN nombre_completo varchar(120);
ALTER TABLE empleado ADD COLUMN cuenta_bancaria varchar(30);
ALTER TABLE usuarios ADD COLUMN avatar varchar(10);
