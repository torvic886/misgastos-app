-- Carita del empleado (DEC-104): HOMBRE o MUJER, como en Usuarios. Vacio = se ven sus iniciales.
-- Solo adorna la lista de Empleados. Todos empiezan vacios y no cambia ningun dato existente.
ALTER TABLE empleado ADD COLUMN avatar varchar(10);
