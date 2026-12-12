-- Orden en nómina (DEC-041): posición de cada empleado en Horas por quincena, Recibos y la exportación de recibos.
-- Vacío = va al final, en orden alfabético. Todos empiezan vacíos: el orden no cambia hasta llenarlo.
ALTER TABLE empleado ADD COLUMN orden_nomina integer;
