-- Tipo de salario por empleado: FIJO (el salario_mensual escrito), MINIMO (el mínimo vigente de cada quincena)
-- o MINIMO_MAS_ADICIONAL (mínimo vigente + adicional_salario). Todos empiezan como FIJO: nada cambia hasta elegir otro tipo.
ALTER TABLE empleado ADD COLUMN tipo_salario varchar(25) not null default 'FIJO';
ALTER TABLE empleado ADD COLUMN adicional_salario bigint not null default 0;
