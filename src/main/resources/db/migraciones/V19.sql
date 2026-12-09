-- Refuerzo de recaudo: el turno lleva una persona mas los dias 1 y 16 (si cae domingo, el lunes). Empieza desmarcado
ALTER TABLE turno ADD COLUMN refuerzo_recaudo boolean not null default 0;
