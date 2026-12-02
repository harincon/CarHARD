-- =====================================================================================
-- Reinicio de los datos de demostración
--
-- Borra todo lo que los ensayos hicieron sobre las órdenes de los vehículos demo (placas DEM%):
-- órdenes, historial, diagnósticos, cotizaciones y pruebas de ruta. NO borra usuarios, clientes,
-- vehículos ni catálogos.
--
-- Uso (base carhard, NUNCA carhard_test):
--   1. Ejecutar este script en pgAdmin (Query Tool) o con psql.
--   2. Reiniciar la aplicación: data-demo.sql vuelve a crear las órdenes demo en su fase inicial.
--      (También puede ejecutar sql/data-demo.sql a mano justo después de este script.)
-- =====================================================================================

DELETE FROM detalles_cotizacion
WHERE id_cotizacion IN (
    SELECT c.id_cotizacion
    FROM cotizaciones c
    JOIN diagnosticos d ON d.id_diagnostico = c.id_diagnostico
    JOIN ordenes_trabajo o ON o.id_orden = d.id_orden
    JOIN vehiculos v ON v.id_vehiculo = o.id_vehiculo
    WHERE v.placa LIKE 'DEM%');

DELETE FROM cotizaciones
WHERE id_diagnostico IN (
    SELECT d.id_diagnostico
    FROM diagnosticos d
    JOIN ordenes_trabajo o ON o.id_orden = d.id_orden
    JOIN vehiculos v ON v.id_vehiculo = o.id_vehiculo
    WHERE v.placa LIKE 'DEM%');

DELETE FROM diagnosticos
WHERE id_orden IN (
    SELECT o.id_orden FROM ordenes_trabajo o JOIN vehiculos v ON v.id_vehiculo = o.id_vehiculo WHERE v.placa LIKE 'DEM%');

DELETE FROM pruebas_ruta
WHERE id_orden IN (
    SELECT o.id_orden FROM ordenes_trabajo o JOIN vehiculos v ON v.id_vehiculo = o.id_vehiculo WHERE v.placa LIKE 'DEM%');

DELETE FROM historial_estados
WHERE id_orden IN (
    SELECT o.id_orden FROM ordenes_trabajo o JOIN vehiculos v ON v.id_vehiculo = o.id_vehiculo WHERE v.placa LIKE 'DEM%');

DELETE FROM ordenes_trabajo
WHERE id_vehiculo IN (SELECT id_vehiculo FROM vehiculos WHERE placa LIKE 'DEM%');
