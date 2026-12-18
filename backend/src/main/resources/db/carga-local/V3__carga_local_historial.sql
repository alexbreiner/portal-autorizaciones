-- Solo para entorno local y pruebas: AF-88412 (paciente de diálisis del incidente) con 5.000 autorizaciones
-- históricas, para medir el GET en el peor caso real (3.100 afiliados tienen entre 1.500 y 5.200).
INSERT INTO autorizacion (id, afiliado_id, fecha_solicitud, cups, codigo_diagnostico, fecha_programada,
                          valor_estimado, observaciones, estado, motivo, vigente_hasta)
SELECT NEXT VALUE FOR autorizacion_seq,
       'AF-88412',
       DATEADD('HOUR', -8 * x, TIMESTAMP WITH TIME ZONE '2026-11-17 08:00:00-05:00'),
       CASE MOD(x, 3) WHEN 0 THEN '399501' WHEN 1 THEN '881602' ELSE '890201' END,
       'N18.6',
       CAST(DATEADD('HOUR', -8 * x + 48, TIMESTAMP '2026-11-17 08:00:00') AS DATE),
       350000,
       NULL,
       'APROBADA',
       NULL,
       CAST(DATEADD('HOUR', -8 * x + 48 + 720, TIMESTAMP '2026-11-17 08:00:00') AS DATE)
FROM (SELECT "X" AS x FROM SYSTEM_RANGE(1, 5000)) serie;

INSERT INTO autorizacion (id, afiliado_id, fecha_solicitud, cups, codigo_diagnostico, fecha_programada,
                          valor_estimado, observaciones, estado, motivo, vigente_hasta) VALUES
(NEXT VALUE FOR autorizacion_seq, 'AF-10233', TIMESTAMP WITH TIME ZONE '2026-10-27 08:01:15-05:00', '881602', 'K80.2',
 DATE '2026-11-03', 240000, NULL, 'APROBADA', NULL, DATE '2026-12-03'),
(NEXT VALUE FOR autorizacion_seq, 'AF-10233', TIMESTAMP WITH TIME ZONE '2026-10-27 08:08:12-05:00', '890201', 'K80.2',
 DATE '2026-11-10', 85000, NULL, 'APROBADA', NULL, DATE '2026-12-10');
