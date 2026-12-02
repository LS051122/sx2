-- This also normalizes the initial sensor samples loaded by the module-three demo.
UPDATE device_metric
SET unit = '℃'
WHERE metric_code = 'AIR_TEMP' AND CAST(unit AS BINARY) = CAST('°C' AS BINARY);
