-- Corrige la "última modificación" de los bienes que se modificaron antes de existir el historial:
-- no se sabe quién los modificó, así que no se le atribuye a quien los capturó.
UPDATE bien_mueble   SET actualizado_por = NULL WHERE actualizado_en > creado_en + INTERVAL '2 seconds';
UPDATE bien_inmueble SET actualizado_por = NULL WHERE actualizado_en > creado_en + INTERVAL '2 seconds';
UPDATE vehiculo      SET actualizado_por = NULL WHERE actualizado_en > creado_en + INTERVAL '2 seconds';

-- Si la última modificación fue un traspaso autorizado, sí se sabe: quien lo autorizó
UPDATE bien_mueble b
SET actualizado_por = t.resuelto_por_id
FROM (
    SELECT DISTINCT ON (d.bien_mueble_id) d.bien_mueble_id, s.resuelto_por_id, s.fecha_resolucion
    FROM solicitud_traspaso_detalle d
    JOIN solicitud_traspaso s ON s.id = d.solicitud_id
    WHERE s.estatus = 'AUTORIZADA'
    ORDER BY d.bien_mueble_id, s.fecha_resolucion DESC
) t
WHERE t.bien_mueble_id = b.id
  AND b.actualizado_por IS NULL
  AND b.actualizado_en BETWEEN t.fecha_resolucion - INTERVAL '5 seconds' AND t.fecha_resolucion + INTERVAL '5 seconds';
