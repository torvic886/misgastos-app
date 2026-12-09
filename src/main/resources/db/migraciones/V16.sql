-- Datos de nomina del empleado: cedula, cargo y salario mensual, vacios en los empleados existentes
ALTER TABLE empleado ADD COLUMN cedula varchar(20);
ALTER TABLE empleado ADD COLUMN cargo varchar(60);
ALTER TABLE empleado ADD COLUMN salario_mensual integer;