-- Local fixture identities for the module3-demo profile. No login credentials are provisioned.
INSERT INTO sys_user (id, username, real_name, role_id, enabled, password_hash, created_at) VALUES
(1, 'demo_admin', '演示管理员', 1, TRUE, '!no-login', UTC_TIMESTAMP(6)),
(2, 'demo_ops', '演示运维', 2, TRUE, '!no-login', UTC_TIMESTAMP(6)),
(3, 'demo_farmer', '演示农户', 3, TRUE, '!no-login', UTC_TIMESTAMP(6)),
(4, 'demo_other', '另一演示农户', 3, TRUE, '!no-login', UTC_TIMESTAMP(6));

INSERT INTO plot (id, name, crop_type, area, location, longitude, latitude, farmer_id, created_at, updated_at) VALUES
(1, '一号大棚', '番茄', 12.50, '示范园东区', 106.5, 29.5, 3, UTC_TIMESTAMP(6), UTC_TIMESTAMP(6)),
(2, '二号地块', '玉米', 8.00, '示范园西区', 106.49, 29.51, 4, UTC_TIMESTAMP(6), UTC_TIMESTAMP(6));

INSERT INTO sys_user_plot (user_id, plot_id) VALUES (2, 1), (3, 1), (4, 2);

INSERT INTO device (id, code, name, plot_id, type, metric_codes, run_status, locked, last_seen_at, last_source) VALUES
(1, 'SIM-SENSOR', '模拟环境传感器', 1, 'SENSOR', JSON_ARRAY('AIR_TEMP', 'AIR_HUMIDITY'), 'UNKNOWN', FALSE, UTC_TIMESTAMP(6), 'SIMULATOR'),
(2, 'SIM-PUMP', '模拟水泵', 1, 'PUMP', JSON_ARRAY(), 'STOPPED', FALSE, UTC_TIMESTAMP(6), 'SIMULATOR'),
(3, 'SIM-OFFLINE', '离线演示风机', 1, 'FAN', JSON_ARRAY(), 'UNKNOWN', FALSE, NULL, NULL),
(4, 'SIM-PRIVATE', '二号地块模拟水泵', 2, 'PUMP', JSON_ARRAY(), 'STOPPED', FALSE, UTC_TIMESTAMP(6), 'SIMULATOR');

INSERT INTO device_metric (device_id, metric_code, value, unit, collected_at, quality, source) VALUES
(1, 'AIR_TEMP', 22.50, '°C', UTC_TIMESTAMP(6) - INTERVAL 5 MINUTE, 'VALID', 'SIMULATOR'),
(1, 'AIR_TEMP', 23.10, '°C', UTC_TIMESTAMP(6), 'VALID', 'SIMULATOR'),
(1, 'AIR_HUMIDITY', 64, '%', UTC_TIMESTAMP(6), 'VALID', 'SIMULATOR');

INSERT INTO farm_task (id, title, plot_id, type, planned_start, planned_end, description, status, assignee_id, actual_start)
VALUES (1, '演示执行中的巡检', 1, 'INSPECTION', UTC_TIMESTAMP(6) - INTERVAL 2 HOUR, UTC_TIMESTAMP(6) + INTERVAL 2 HOUR,
        '为接口自测预置已执行两小时的工单', 'IN_PROGRESS', 3, UTC_TIMESTAMP(6) - INTERVAL 2 HOUR);
