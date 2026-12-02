-- =====================================================================================
-- Datos de demostración (ningún dato se carga desde Java).
-- Se cargan en el perfil por defecto (application.properties) y NO en las pruebas
-- automáticas (application-test.properties). Todas las sentencias son idempotentes.
-- Clave de los usuarios demo: CarHARD2026*  (guardada aquí ya convertida en hash PBKDF2)
-- =====================================================================================

-- Un segundo mecánico y un segundo cliente
INSERT INTO usuarios (nombre_completo, nombre_usuario, password_hash, activo, debe_cambiar_clave, id_rol)
SELECT v.nombre_completo, v.nombre_usuario, v.password_hash, TRUE, FALSE, r.id_rol
FROM (VALUES
    ('Mecánico de prueba 2', 'mecanico2', 'pbkdf2$120000$5LtuVuDZBFqPYNd53bI8gQ==$C77WJNO8J5pitgJa8wbjdJeds80uw193sdPqjYbBeNM=', 'MECANICO'),
    ('Cliente Dos', 'cliente.dos', 'pbkdf2$120000$VQpIq4VUVjQr4j7wHABqiA==$h054S0O2aEC5vuoaVxOVzMVw3cbiNF77zP5Nom57qqQ=', 'CLIENTE')
) AS v(nombre_completo, nombre_usuario, password_hash, rol)
JOIN roles r ON r.nombre_rol = v.rol
ON CONFLICT (nombre_usuario) DO NOTHING;

INSERT INTO clientes (documento, nombres, telefono, direccion, id_usuario)
SELECT '1000000002', 'Cliente Dos', '3000000002', 'Floridablanca', u.id_usuario
FROM usuarios u
WHERE u.nombre_usuario = 'cliente.dos'
ON CONFLICT DO NOTHING;

-- Vehículos: tres de cliente.demo y uno de cliente.dos
INSERT INTO vehiculos (placa, marca, modelo, anio, color, vin, kilometraje, id_cliente)
SELECT v.placa, v.marca, v.modelo, v.anio, v.color, NULL, v.km, c.id_cliente
FROM (VALUES
    ('DEM001', 'Chevrolet', 'Spark', 2018, 'Rojo', 45000, '1000000001'),
    ('DEM002', 'Mazda', '3', 2021, 'Gris', 40000, '1000000001'),
    ('DEM004', 'Renault', 'Duster', 2019, 'Blanco', 62000, '1000000001'),
    ('DEM003', 'Renault', 'Logan', 2016, 'Azul', 98000, '1000000002')
) AS v(placa, marca, modelo, anio, color, km, documento)
JOIN clientes c ON c.documento = v.documento
ON CONFLICT (placa) DO NOTHING;

-- Órdenes en distintas fases del flujo
INSERT INTO ordenes_trabajo (numero_orden, motivo_ingreso, fecha_ingreso, estado, id_vehiculo, id_recepcionista, id_mecanico)
SELECT o.numero, o.motivo, CAST(o.fecha AS TIMESTAMP), o.estado, v.id_vehiculo, r.id_usuario, m.id_usuario
FROM (VALUES
    ('OT-2026-0001', 'Suena raro al frenar', '2026-11-24 08:30', 'RECIBIDO', 'DEM001', NULL),
    ('OT-2026-0002', 'Revisión de los 40.000 km', '2026-11-24 09:15', 'EN_DIAGNOSTICO', 'DEM002', 'mecanico'),
    ('OT-2026-0003', 'Ruido en la suspensión delantera', '2026-11-24 10:00', 'EN_DIAGNOSTICO', 'DEM003', 'mecanico2'),
    ('OT-2026-0004', 'Frena con vibración', '2026-11-23 16:45', 'ESPERANDO_APROBACION', 'DEM004', 'mecanico')
) AS o(numero, motivo, fecha, estado, placa, mecanico)
JOIN vehiculos v ON v.placa = o.placa
JOIN usuarios r ON r.nombre_usuario = 'recepcionista'
LEFT JOIN usuarios m ON m.nombre_usuario = o.mecanico
ON CONFLICT DO NOTHING;

-- Historial de estados (HU-16), solo para las órdenes demo que aún no lo tienen
INSERT INTO historial_estados (estado_anterior, estado_nuevo, fecha_hora, nota, id_orden, id_usuario)
SELECT h.anterior, h.nuevo, CAST(h.fecha AS TIMESTAMP), h.nota, o.id_orden, u.id_usuario
FROM (VALUES
    ('OT-2026-0001', NULL, 'RECIBIDO', '2026-11-24 08:30', 'Orden abierta', 'recepcionista'),
    ('OT-2026-0002', NULL, 'RECIBIDO', '2026-11-24 09:15', 'Orden abierta', 'recepcionista'),
    ('OT-2026-0002', 'RECIBIDO', 'EN_DIAGNOSTICO', '2026-11-24 09:20', 'Asignada a Mecanico de prueba', 'recepcionista'),
    ('OT-2026-0003', NULL, 'RECIBIDO', '2026-11-24 10:00', 'Orden abierta', 'recepcionista'),
    ('OT-2026-0003', 'RECIBIDO', 'EN_DIAGNOSTICO', '2026-11-24 10:05', 'Asignada a Mecánico de prueba 2', 'recepcionista'),
    ('OT-2026-0004', NULL, 'RECIBIDO', '2026-11-23 16:45', 'Orden abierta', 'recepcionista'),
    ('OT-2026-0004', 'RECIBIDO', 'EN_DIAGNOSTICO', '2026-11-23 16:50', 'Asignada a Mecanico de prueba', 'recepcionista'),
    ('OT-2026-0004', 'EN_DIAGNOSTICO', 'EN_REVISION_TECNICA', '2026-11-24 11:00', 'Diagnóstico DX-2026-0001 enviado a revisión', 'mecanico'),
    ('OT-2026-0004', 'EN_REVISION_TECNICA', 'ESPERANDO_APROBACION', '2026-11-24 12:00', 'Diagnóstico DX-2026-0001 aprobado; cotización enviada al cliente', 'jefe')
) AS h(numero, anterior, nuevo, fecha, nota, usuario)
JOIN ordenes_trabajo o ON o.numero_orden = h.numero
JOIN vehiculos v ON v.id_vehiculo = o.id_vehiculo AND v.placa LIKE 'DEM%'
JOIN usuarios u ON u.nombre_usuario = h.usuario
WHERE NOT EXISTS (SELECT 1 FROM historial_estados x WHERE x.id_orden = o.id_orden);

-- Diagnóstico aprobado por el jefe y cotización del ejemplo de la especificación (HU-12):
-- Pastillas de freno 120.000 x1 + mano de obra 60.000 = subtotal 180.000, IVA 19 % 34.200, total 214.200
INSERT INTO diagnosticos (serial, hallazgos, fecha, estado_revision, observacion_jefe, id_orden, id_mecanico, id_jefe)
SELECT 'DX-2026-0001', 'Pastillas delanteras gastadas al 90 %. Discos con desgaste normal.',
       CAST('2026-11-24 11:00' AS TIMESTAMP), 'APROBADO', NULL, o.id_orden, m.id_usuario, j.id_usuario
FROM ordenes_trabajo o
JOIN vehiculos v ON v.id_vehiculo = o.id_vehiculo AND v.placa = 'DEM004'
JOIN usuarios m ON m.nombre_usuario = 'mecanico'
JOIN usuarios j ON j.nombre_usuario = 'jefe'
WHERE o.numero_orden = 'OT-2026-0004'
ON CONFLICT DO NOTHING;

INSERT INTO cotizaciones (subtotal, porcentaje_iva, total, estado, fecha_respuesta, id_diagnostico)
SELECT 180000, 19.00, 214200, 'PENDIENTE', NULL, d.id_diagnostico
FROM diagnosticos d
JOIN ordenes_trabajo o ON o.id_orden = d.id_orden
JOIN vehiculos v ON v.id_vehiculo = o.id_vehiculo AND v.placa = 'DEM004'
WHERE d.serial = 'DX-2026-0001'
ON CONFLICT DO NOTHING;

INSERT INTO detalles_cotizacion (tipo, descripcion, cantidad, valor_unitario, id_cotizacion, id_repuesto, id_servicio)
SELECT x.tipo, x.descripcion, 1, x.valor, c.id_cotizacion, r.id_repuesto, NULL
FROM (VALUES
    ('REPUESTO', 'Pastillas de freno', 120000, 'REP-001'),
    ('MANO_OBRA', 'Mano de obra cambio de pastillas', 60000, NULL)
) AS x(tipo, descripcion, valor, codigo)
JOIN diagnosticos d ON d.serial = 'DX-2026-0001'
JOIN ordenes_trabajo o ON o.id_orden = d.id_orden
JOIN vehiculos v ON v.id_vehiculo = o.id_vehiculo AND v.placa = 'DEM004'
JOIN cotizaciones c ON c.id_diagnostico = d.id_diagnostico
LEFT JOIN repuestos r ON r.codigo = x.codigo
WHERE NOT EXISTS (SELECT 1 FROM detalles_cotizacion y WHERE y.id_cotizacion = c.id_cotizacion);

-- =====================================================================================
-- Flujo completo: órdenes 0005 a 0009 (reparación, prueba de ruta, listo y dos entregadas)
-- Las órdenes y su historial llevan fechas fijas de noviembre de 2026; solo la respuesta de las
-- cotizaciones es relativa a now() para que el dashboard del mes en curso siempre tenga valor.
-- =====================================================================================

-- Tres vehículos más: uno de cliente.demo y dos de cliente.dos
INSERT INTO vehiculos (placa, marca, modelo, anio, color, vin, kilometraje, id_cliente)
SELECT v.placa, v.marca, v.modelo, v.anio, v.color, NULL, v.km, c.id_cliente
FROM (VALUES
    ('DEM005', 'Chevrolet', 'Aveo', 2017, 'Verde', 71000, '1000000001'),
    ('DEM006', 'Kia', 'Picanto', 2020, 'Naranja', 28000, '1000000002'),
    ('DEM007', 'Toyota', 'Corolla', 2015, 'Plateado', 112000, '1000000002')
) AS v(placa, marca, modelo, anio, color, km, documento)
JOIN clientes c ON c.documento = v.documento
ON CONFLICT (placa) DO NOTHING;

-- Órdenes: 0005 en reparación, 0006 en prueba de ruta, 0007 lista y 0008/0009 entregadas (Mazda DEM002)
INSERT INTO ordenes_trabajo (numero_orden, motivo_ingreso, fecha_ingreso, fecha_entrega, estado, id_vehiculo, id_recepcionista, id_mecanico)
SELECT o.numero, o.motivo, CAST(o.ingreso AS TIMESTAMP), CAST(o.entrega AS TIMESTAMP), o.estado, v.id_vehiculo, r.id_usuario, m.id_usuario
FROM (VALUES
    ('OT-2026-0005', 'Cambio de pastillas y discos; chillido al frenar', '2026-11-25 09:00', NULL, 'EN_REPARACION', 'DEM005', 'mecanico'),
    ('OT-2026-0006', 'Cambio de aceite y filtro', '2026-11-26 08:00', NULL, 'EN_PRUEBA_DE_RUTA', 'DEM006', 'mecanico2'),
    ('OT-2026-0007', 'Alineación, balanceo y revisión de bujías', '2026-11-24 14:00', NULL, 'LISTO', 'DEM007', 'mecanico'),
    ('OT-2026-0008', 'Cambio de aceite y filtro', '2026-11-02 08:00', '2026-11-06 17:00', 'ENTREGADO', 'DEM002', 'mecanico'),
    ('OT-2026-0009', 'Cambio de bujías', '2026-11-12 08:30', '2026-11-17 16:00', 'ENTREGADO', 'DEM002', 'mecanico')
) AS o(numero, motivo, ingreso, entrega, estado, placa, mecanico)
JOIN vehiculos v ON v.placa = o.placa
JOIN usuarios r ON r.nombre_usuario = 'recepcionista'
JOIN usuarios m ON m.nombre_usuario = o.mecanico
ON CONFLICT DO NOTHING;

-- Historial coherente de cada orden (siempre empieza en NULL -> RECIBIDO), solo si la orden aún no tiene
INSERT INTO historial_estados (estado_anterior, estado_nuevo, fecha_hora, nota, id_orden, id_usuario)
SELECT h.anterior, h.nuevo, CAST(h.fecha AS TIMESTAMP), h.nota, o.id_orden, u.id_usuario
FROM (VALUES
    ('OT-2026-0005', NULL, 'RECIBIDO', '2026-11-25 09:00', 'Orden abierta', 'recepcionista'),
    ('OT-2026-0005', 'RECIBIDO', 'EN_DIAGNOSTICO', '2026-11-25 09:10', 'Asignada a Mecanico de prueba', 'recepcionista'),
    ('OT-2026-0005', 'EN_DIAGNOSTICO', 'EN_REVISION_TECNICA', '2026-11-25 11:30', 'Diagnóstico DX-2026-0002 enviado a revisión', 'mecanico'),
    ('OT-2026-0005', 'EN_REVISION_TECNICA', 'ESPERANDO_APROBACION', '2026-11-25 14:00', 'Diagnóstico DX-2026-0002 aprobado; cotización enviada al cliente', 'jefe'),
    ('OT-2026-0005', 'ESPERANDO_APROBACION', 'EN_REPARACION', '2026-11-26 08:30', 'Cotización aprobada por el cliente', 'cliente.demo'),

    ('OT-2026-0006', NULL, 'RECIBIDO', '2026-11-26 08:00', 'Orden abierta', 'recepcionista'),
    ('OT-2026-0006', 'RECIBIDO', 'EN_DIAGNOSTICO', '2026-11-26 08:10', 'Asignada a Mecánico de prueba 2', 'recepcionista'),
    ('OT-2026-0006', 'EN_DIAGNOSTICO', 'EN_REVISION_TECNICA', '2026-11-26 10:00', 'Diagnóstico DX-2026-0003 enviado a revisión', 'mecanico2'),
    ('OT-2026-0006', 'EN_REVISION_TECNICA', 'ESPERANDO_APROBACION', '2026-11-26 12:00', 'Diagnóstico DX-2026-0003 aprobado; cotización enviada al cliente', 'jefe'),
    ('OT-2026-0006', 'ESPERANDO_APROBACION', 'EN_REPARACION', '2026-11-27 09:00', 'Cotización aprobada por el cliente', 'cliente.dos'),
    ('OT-2026-0006', 'EN_REPARACION', 'EN_PRUEBA_DE_RUTA', '2026-11-30 16:00', 'Reparación terminada; pasa a prueba de ruta', 'mecanico2'),

    ('OT-2026-0007', NULL, 'RECIBIDO', '2026-11-24 14:00', 'Orden abierta', 'recepcionista'),
    ('OT-2026-0007', 'RECIBIDO', 'EN_DIAGNOSTICO', '2026-11-24 14:10', 'Asignada a Mecanico de prueba', 'recepcionista'),
    ('OT-2026-0007', 'EN_DIAGNOSTICO', 'EN_REVISION_TECNICA', '2026-11-24 16:00', 'Diagnóstico DX-2026-0004 enviado a revisión', 'mecanico'),
    ('OT-2026-0007', 'EN_REVISION_TECNICA', 'ESPERANDO_APROBACION', '2026-11-25 08:30', 'Diagnóstico DX-2026-0004 aprobado; cotización enviada al cliente', 'jefe'),
    ('OT-2026-0007', 'ESPERANDO_APROBACION', 'EN_REPARACION', '2026-11-25 10:00', 'Cotización aprobada por el cliente', 'cliente.dos'),
    ('OT-2026-0007', 'EN_REPARACION', 'EN_PRUEBA_DE_RUTA', '2026-11-28 15:00', 'Reparación terminada; pasa a prueba de ruta', 'mecanico'),
    ('OT-2026-0007', 'EN_PRUEBA_DE_RUTA', 'LISTO', '2026-11-30 11:00', 'Prueba de ruta aprobada; el vehículo está listo para entrega', 'jefe'),

    ('OT-2026-0008', NULL, 'RECIBIDO', '2026-11-02 08:00', 'Orden abierta', 'recepcionista'),
    ('OT-2026-0008', 'RECIBIDO', 'EN_DIAGNOSTICO', '2026-11-02 08:10', 'Asignada a Mecanico de prueba', 'recepcionista'),
    ('OT-2026-0008', 'EN_DIAGNOSTICO', 'EN_REVISION_TECNICA', '2026-11-02 10:00', 'Diagnóstico DX-2026-0005 enviado a revisión', 'mecanico'),
    ('OT-2026-0008', 'EN_REVISION_TECNICA', 'ESPERANDO_APROBACION', '2026-11-02 12:00', 'Diagnóstico DX-2026-0005 aprobado; cotización enviada al cliente', 'jefe'),
    ('OT-2026-0008', 'ESPERANDO_APROBACION', 'EN_REPARACION', '2026-11-03 09:00', 'Cotización aprobada por el cliente', 'cliente.demo'),
    ('OT-2026-0008', 'EN_REPARACION', 'EN_PRUEBA_DE_RUTA', '2026-11-04 15:00', 'Reparación terminada; pasa a prueba de ruta', 'mecanico'),
    ('OT-2026-0008', 'EN_PRUEBA_DE_RUTA', 'LISTO', '2026-11-05 10:00', 'Prueba de ruta aprobada; el vehículo está listo para entrega', 'jefe'),
    ('OT-2026-0008', 'LISTO', 'ENTREGADO', '2026-11-06 17:00', 'Vehículo entregado al cliente', 'recepcionista'),

    ('OT-2026-0009', NULL, 'RECIBIDO', '2026-11-12 08:30', 'Orden abierta', 'recepcionista'),
    ('OT-2026-0009', 'RECIBIDO', 'EN_DIAGNOSTICO', '2026-11-12 08:40', 'Asignada a Mecanico de prueba', 'recepcionista'),
    ('OT-2026-0009', 'EN_DIAGNOSTICO', 'EN_REVISION_TECNICA', '2026-11-12 10:30', 'Diagnóstico DX-2026-0006 enviado a revisión', 'mecanico'),
    ('OT-2026-0009', 'EN_REVISION_TECNICA', 'ESPERANDO_APROBACION', '2026-11-12 12:30', 'Diagnóstico DX-2026-0006 aprobado; cotización enviada al cliente', 'jefe'),
    ('OT-2026-0009', 'ESPERANDO_APROBACION', 'EN_REPARACION', '2026-11-13 09:00', 'Cotización aprobada por el cliente', 'cliente.demo'),
    ('OT-2026-0009', 'EN_REPARACION', 'EN_PRUEBA_DE_RUTA', '2026-11-14 15:00', 'Reparación terminada; pasa a prueba de ruta', 'mecanico'),
    ('OT-2026-0009', 'EN_PRUEBA_DE_RUTA', 'LISTO', '2026-11-16 10:00', 'Prueba de ruta aprobada; el vehículo está listo para entrega', 'jefe'),
    ('OT-2026-0009', 'LISTO', 'ENTREGADO', '2026-11-17 16:00', 'Vehículo entregado al cliente', 'recepcionista')
) AS h(numero, anterior, nuevo, fecha, nota, usuario)
JOIN ordenes_trabajo o ON o.numero_orden = h.numero
JOIN vehiculos v ON v.id_vehiculo = o.id_vehiculo AND v.placa = CASE o.numero_orden WHEN 'OT-2026-0005' THEN 'DEM005' WHEN 'OT-2026-0006' THEN 'DEM006' WHEN 'OT-2026-0007' THEN 'DEM007' ELSE 'DEM002' END
JOIN usuarios u ON u.nombre_usuario = h.usuario
WHERE NOT EXISTS (SELECT 1 FROM historial_estados x WHERE x.id_orden = o.id_orden);

-- Notas de avance del mecánico (una línea por nota: "dd/MM/yyyy HH:mm · Autor: texto"; @ = nombre del mecánico)
UPDATE ordenes_trabajo o
SET notas_avance = replace(x.plantilla, '@', m.nombre_completo)
FROM (VALUES
    ('OT-2026-0005', '26/11/2026 10:15 · @: Pastillas y discos delanteros desmontados' || chr(10)
                  || '27/11/2026 15:40 · @: Pastillas nuevas instaladas; falta purgar el sistema de frenos'),
    ('OT-2026-0006', '27/11/2026 11:00 · @: Aceite y filtro cambiados; revisión de niveles lista'),
    ('OT-2026-0007', '26/11/2026 09:20 · @: Alineación y balanceo hechos; bujías cambiadas'),
    ('OT-2026-0008', '03/11/2026 14:00 · @: Aceite y filtro cambiados'),
    ('OT-2026-0009', '13/11/2026 14:30 · @: Bujías nuevas instaladas')
) AS x(numero, plantilla), usuarios m, vehiculos v
WHERE o.numero_orden = x.numero AND o.notas_avance IS NULL AND m.id_usuario = o.id_mecanico
  AND v.id_vehiculo = o.id_vehiculo
  AND v.placa = CASE o.numero_orden WHEN 'OT-2026-0005' THEN 'DEM005' WHEN 'OT-2026-0006' THEN 'DEM006' WHEN 'OT-2026-0007' THEN 'DEM007' ELSE 'DEM002' END;

-- Pruebas de ruta aprobadas de las órdenes que ya pasaron de esa fase
INSERT INTO pruebas_ruta (resultado, observaciones, fecha, id_orden, id_jefe)
SELECT 'APROBADA', NULL, CAST(p.fecha AS TIMESTAMP), o.id_orden, j.id_usuario
FROM (VALUES
    ('OT-2026-0007', '2026-11-30 11:00'),
    ('OT-2026-0008', '2026-11-05 10:00'),
    ('OT-2026-0009', '2026-11-16 10:00')
) AS p(numero, fecha)
JOIN ordenes_trabajo o ON o.numero_orden = p.numero
JOIN vehiculos v ON v.id_vehiculo = o.id_vehiculo AND v.placa = CASE o.numero_orden WHEN 'OT-2026-0005' THEN 'DEM005' WHEN 'OT-2026-0006' THEN 'DEM006' WHEN 'OT-2026-0007' THEN 'DEM007' ELSE 'DEM002' END
JOIN usuarios j ON j.nombre_usuario = 'jefe'
WHERE NOT EXISTS (SELECT 1 FROM pruebas_ruta x WHERE x.id_orden = o.id_orden);

-- Diagnósticos aprobados DX-2026-0002 a DX-2026-0006
INSERT INTO diagnosticos (serial, hallazgos, fecha, estado_revision, observacion_jefe, id_orden, id_mecanico, id_jefe)
SELECT d.serial, d.hallazgos, CAST(d.fecha AS TIMESTAMP), 'APROBADO', NULL, o.id_orden, o.id_mecanico, j.id_usuario
FROM (VALUES
    ('DX-2026-0002', 'OT-2026-0005', 'Pastillas delanteras gastadas al 90 %. Discos en buen estado.', '2026-11-25 11:30'),
    ('DX-2026-0003', 'OT-2026-0006', 'Aceite degradado y filtro saturado; niveles en orden.', '2026-11-26 10:00'),
    ('DX-2026-0004', 'OT-2026-0007', 'Desalineación leve y bujías desgastadas.', '2026-11-24 16:00'),
    ('DX-2026-0005', 'OT-2026-0008', 'Aceite degradado y filtro saturado.', '2026-11-02 10:00'),
    ('DX-2026-0006', 'OT-2026-0009', 'Bujías con desgaste en los electrodos.', '2026-11-12 10:30')
) AS d(serial, numero, hallazgos, fecha)
JOIN ordenes_trabajo o ON o.numero_orden = d.numero
JOIN vehiculos v ON v.id_vehiculo = o.id_vehiculo AND v.placa = CASE o.numero_orden WHEN 'OT-2026-0005' THEN 'DEM005' WHEN 'OT-2026-0006' THEN 'DEM006' WHEN 'OT-2026-0007' THEN 'DEM007' ELSE 'DEM002' END
JOIN usuarios j ON j.nombre_usuario = 'jefe'
WHERE o.id_mecanico IS NOT NULL
ON CONFLICT DO NOTHING;

-- Cotizaciones aprobadas. fecha_respuesta cae en el mes de la carga (nunca en el futuro) para que el
-- dashboard tenga valor; en otro mes se reinicia la demo con sql/demo-reset.sql
INSERT INTO cotizaciones (subtotal, porcentaje_iva, total, estado, fecha_respuesta, id_diagnostico)
SELECT c.subtotal, 19.00, c.total, 'APROBADA', CAST(LEAST(now(), date_trunc('month', now()) + c.desplazamiento) AS TIMESTAMP), d.id_diagnostico
FROM (VALUES
    ('DX-2026-0002', 180000, 214200, INTERVAL '1 hour'),
    ('DX-2026-0003', 105000, 124950, INTERVAL '2 hours'),
    ('DX-2026-0004', 142000, 168980, INTERVAL '3 hours'),
    ('DX-2026-0005', 105000, 124950, INTERVAL '4 hours'),
    ('DX-2026-0006', 112000, 133280, INTERVAL '5 hours')
) AS c(serial, subtotal, total, desplazamiento)
JOIN diagnosticos d ON d.serial = c.serial
JOIN ordenes_trabajo o ON o.id_orden = d.id_orden
JOIN vehiculos v ON v.id_vehiculo = o.id_vehiculo AND v.placa = CASE o.numero_orden WHEN 'OT-2026-0005' THEN 'DEM005' WHEN 'OT-2026-0006' THEN 'DEM006' WHEN 'OT-2026-0007' THEN 'DEM007' ELSE 'DEM002' END
ON CONFLICT DO NOTHING;

-- Líneas de cada cotización (repuestos y servicios del catálogo y mano de obra)
INSERT INTO detalles_cotizacion (tipo, descripcion, cantidad, valor_unitario, id_cotizacion, id_repuesto, id_servicio)
SELECT x.tipo, x.descripcion, x.cantidad, x.valor, c.id_cotizacion, r.id_repuesto, s.id_servicio
FROM (VALUES
    ('DX-2026-0002', 'REPUESTO', 'Pastillas de freno', 1, 120000, 'REP-001', NULL),
    ('DX-2026-0002', 'MANO_OBRA', 'Mano de obra cambio de pastillas', 1, 60000, NULL, NULL),
    ('DX-2026-0003', 'SERVICIO', 'Cambio de aceite', 1, 80000, NULL, 'Cambio de aceite'),
    ('DX-2026-0003', 'REPUESTO', 'Filtro de aceite', 1, 25000, 'REP-002', NULL),
    ('DX-2026-0004', 'SERVICIO', 'Alineación y balanceo', 1, 70000, NULL, 'Alineación y balanceo'),
    ('DX-2026-0004', 'REPUESTO', 'Bujía', 4, 18000, 'REP-003', NULL),
    ('DX-2026-0005', 'SERVICIO', 'Cambio de aceite', 1, 80000, NULL, 'Cambio de aceite'),
    ('DX-2026-0005', 'REPUESTO', 'Filtro de aceite', 1, 25000, 'REP-002', NULL),
    ('DX-2026-0006', 'REPUESTO', 'Bujía', 4, 18000, 'REP-003', NULL),
    ('DX-2026-0006', 'MANO_OBRA', 'Mano de obra cambio de bujías', 1, 40000, NULL, NULL)
) AS x(serial, tipo, descripcion, cantidad, valor, codigo, servicio)
JOIN diagnosticos d ON d.serial = x.serial
JOIN ordenes_trabajo o ON o.id_orden = d.id_orden
JOIN vehiculos v ON v.id_vehiculo = o.id_vehiculo AND v.placa = CASE o.numero_orden WHEN 'OT-2026-0005' THEN 'DEM005' WHEN 'OT-2026-0006' THEN 'DEM006' WHEN 'OT-2026-0007' THEN 'DEM007' ELSE 'DEM002' END
JOIN cotizaciones c ON c.id_diagnostico = d.id_diagnostico
LEFT JOIN repuestos r ON r.codigo = x.codigo
LEFT JOIN servicios s ON s.nombre = x.servicio
WHERE NOT EXISTS (SELECT 1 FROM detalles_cotizacion y WHERE y.id_cotizacion = c.id_cotizacion);

-- Datos de perfil de los usuarios internos de demostración (solo se completan si están vacíos)
UPDATE usuarios u
SET identificacion = COALESCE(u.identificacion, v.identificacion),
    cargo = COALESCE(u.cargo, v.cargo),
    telefono = COALESCE(u.telefono, v.telefono),
    correo = COALESCE(u.correo, v.correo)
FROM (VALUES
    ('admin', '91234567', 'Gerente del taller', '3101112233', 'admin@carhard.test'),
    ('recepcionista', '1098765432', 'Asesora de servicio', '3102223344', 'recepcion@carhard.test'),
    ('mecanico', '1098111222', 'Mecánico de motor', '3103334455', 'mecanico@carhard.test'),
    ('mecanico2', '1098333444', 'Mecánico de frenos y suspensión', '3104445566', 'mecanico2@carhard.test'),
    ('jefe', '63456789', 'Jefe de taller y control de calidad', '3105556677', 'jefe@carhard.test')
) AS v(nombre_usuario, identificacion, cargo, telefono, correo)
WHERE u.nombre_usuario = v.nombre_usuario;

-- =====================================================================================
-- Más clientes y vehículos de demostración (clave de todos: CarHARD2026*)
-- =====================================================================================
INSERT INTO usuarios (nombre_completo, nombre_usuario, password_hash, activo, debe_cambiar_clave, id_rol, correo)
SELECT v.nombre_completo, v.nombre_usuario, v.password_hash, TRUE, FALSE, r.id_rol, v.correo
FROM (VALUES
    ('Carlos Andrés Rincón', 'cliente.tres', 'pbkdf2$120000$VQpIq4VUVjQr4j7wHABqiA==$h054S0O2aEC5vuoaVxOVzMVw3cbiNF77zP5Nom57qqQ=', 'carlos.rincon@correo.test'),
    ('María Fernanda Duarte', 'cliente.cuatro', 'pbkdf2$120000$VQpIq4VUVjQr4j7wHABqiA==$h054S0O2aEC5vuoaVxOVzMVw3cbiNF77zP5Nom57qqQ=', 'mafe.duarte@correo.test'),
    ('Transportes El Dorado S.A.S.', 'cliente.cinco', 'pbkdf2$120000$VQpIq4VUVjQr4j7wHABqiA==$h054S0O2aEC5vuoaVxOVzMVw3cbiNF77zP5Nom57qqQ=', 'flota@eldorado.test')
) AS v(nombre_completo, nombre_usuario, password_hash, correo)
JOIN roles r ON r.nombre_rol = 'CLIENTE'
ON CONFLICT (nombre_usuario) DO NOTHING;

INSERT INTO clientes (documento, nombres, telefono, direccion, id_usuario)
SELECT v.documento, v.nombres, v.telefono, v.direccion, u.id_usuario
FROM (VALUES
    ('1000000003', 'Carlos Andrés Rincón', '3001234567', 'Piedecuesta', 'cliente.tres'),
    ('1000000004', 'María Fernanda Duarte', '3007654321', 'Girón', 'cliente.cuatro'),
    ('900123456', 'Transportes El Dorado S.A.S.', '6076543210', 'Parque industrial, Bucaramanga', 'cliente.cinco')
) AS v(documento, nombres, telefono, direccion, usuario)
JOIN usuarios u ON u.nombre_usuario = v.usuario
ON CONFLICT DO NOTHING;

INSERT INTO vehiculos (placa, marca, modelo, anio, color, vin, kilometraje, id_cliente)
SELECT v.placa, v.marca, v.modelo, v.anio, v.color, NULL, v.km, c.id_cliente
FROM (VALUES
    ('DEM008', 'Kia', 'Picanto', 2020, 'Plata', 28000, '1000000003'),
    ('DEM009', 'Toyota', 'Hilux', 2018, 'Negro', 115000, '1000000003'),
    ('DEM010', 'Hyundai', 'Tucson', 2022, 'Blanco', 15000, '1000000004'),
    ('DEM011', 'Chevrolet', 'NPR', 2017, 'Blanco', 210000, '900123456'),
    ('DEM012', 'Renault', 'Kangoo', 2019, 'Blanco', 134000, '900123456'),
    ('DEM013', 'Nissan', 'Frontier', 2021, 'Gris', 67000, '900123456')
) AS v(placa, marca, modelo, anio, color, km, documento)
JOIN clientes c ON c.documento = v.documento
ON CONFLICT (placa) DO NOTHING;

-- =====================================================================================
-- Más servicios y repuestos para el catálogo (incluye uno inactivo y un repuesto agotado,
-- para probar editar, activar, desactivar y las cotizaciones)
-- =====================================================================================
INSERT INTO servicios (nombre, descripcion, precio_base, activo)
SELECT v.nombre, v.descripcion, v.precio_base, v.activo
FROM (VALUES
    ('Diagnóstico por escáner', 'Lectura de códigos de falla y revisión de sensores con escáner automotriz', 50000, TRUE),
    ('Revisión preventiva de 20 puntos', 'Inspección general: luces, fluidos, llantas, frenos y suspensión', 35000, TRUE),
    ('Cambio de líquido de frenos', 'Purga y cambio completo del líquido del sistema de frenos', 55000, TRUE),
    ('Rectificación de discos', 'Rectificado de discos de freno en torno', 90000, TRUE),
    ('Cambio de batería', 'Prueba de carga e instalación de batería nueva', 30000, TRUE),
    ('Sincronización electrónica', 'Ajuste de inyección y encendido del motor', 130000, TRUE),
    ('Mantenimiento de suspensión', 'Revisión y cambio de bujes, rótulas y amortiguadores', 150000, TRUE),
    ('Recarga de aire acondicionado', 'Detección de fugas y recarga de gas refrigerante', 120000, TRUE),
    ('Cambio de correa de repartición', 'Cambio de correa, tensor y rodamientos de la distribución', 280000, TRUE),
    ('Lavado de motor', 'Lavado y desengrase del compartimento del motor', 45000, TRUE),
    ('Pulida de focos', 'Restauración de focos opacos (servicio suspendido temporalmente)', 60000, FALSE)
) AS v(nombre, descripcion, precio_base, activo)
ON CONFLICT (nombre) DO NOTHING;

INSERT INTO repuestos (codigo, nombre, precio_unitario, stock, activo)
SELECT v.codigo, v.nombre, v.precio_unitario, v.stock, v.activo
FROM (VALUES
    ('REP-004', 'Filtro de aire', 32000, 25, TRUE),
    ('REP-005', 'Filtro de combustible', 45000, 18, TRUE),
    ('REP-006', 'Batería 12V 45Ah', 380000, 6, TRUE),
    ('REP-007', 'Kit de correa de repartición', 210000, 5, TRUE),
    ('REP-008', 'Amortiguador delantero', 260000, 8, TRUE),
    ('REP-009', 'Disco de freno delantero', 150000, 12, TRUE),
    ('REP-010', 'Líquido de frenos DOT 4 (500 ml)', 18000, 40, TRUE),
    ('REP-011', 'Aceite sintético 10W-40 (galón)', 98000, 22, TRUE),
    ('REP-012', 'Bomba de agua', 175000, 4, TRUE),
    ('REP-013', 'Kit de embrague', 640000, 2, TRUE),
    ('REP-014', 'Radiador', 420000, 0, TRUE),
    ('REP-015', 'Plumillas limpiabrisas (par)', 28000, 30, TRUE),
    ('REP-016', 'Termostato', 38000, 15, FALSE)
) AS v(codigo, nombre, precio_unitario, stock, activo)
ON CONFLICT (codigo) DO NOTHING;
