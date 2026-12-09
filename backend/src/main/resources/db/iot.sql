CREATE TABLE IF NOT EXISTS device (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    code VARCHAR(50) NOT NULL UNIQUE,
    name VARCHAR(50) NOT NULL,
    plot_id BIGINT NOT NULL,
    type VARCHAR(16) NOT NULL,
    metric_codes VARCHAR(100) NOT NULL,
    run_status VARCHAR(16) NOT NULL DEFAULT 'UNKNOWN',
    locked BOOLEAN NOT NULL DEFAULT FALSE,
    lock_reason VARCHAR(200),
    last_seen_at DATETIME(6),
    FOREIGN KEY (plot_id) REFERENCES agri_plot(id),
    INDEX idx_device_plot (plot_id)
);

CREATE TABLE IF NOT EXISTS device_metric (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    device_id BIGINT NOT NULL,
    metric_code VARCHAR(32) NOT NULL,
    metric_value DECIMAL(18,6),
    unit VARCHAR(10) NOT NULL,
    quality VARCHAR(16) NOT NULL,
    collected_at DATETIME(6) NOT NULL,
    FOREIGN KEY (device_id) REFERENCES device(id),
    UNIQUE (device_id, metric_code, collected_at),
    INDEX idx_metric_time (collected_at)
);

CREATE TABLE IF NOT EXISTS control_command (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    device_id BIGINT NOT NULL,
    operator_id BIGINT NOT NULL,
    request_id VARCHAR(36) NOT NULL,
    action VARCHAR(8) NOT NULL,
    status VARCHAR(16) NOT NULL,
    reason VARCHAR(200),
    created_at DATETIME(6) NOT NULL,
    dispatched_at DATETIME(6),
    finished_at DATETIME(6),
    FOREIGN KEY (device_id) REFERENCES device(id),
    UNIQUE (operator_id, device_id, request_id),
    INDEX idx_command_queue (status, created_at)
);

CREATE TABLE IF NOT EXISTS control_batch (
    operator_id BIGINT NOT NULL,
    request_id VARCHAR(36) NOT NULL,
    action VARCHAR(8) NOT NULL,
    device_ids VARCHAR(400) NOT NULL,
    result_json TEXT NOT NULL,
    PRIMARY KEY (operator_id, request_id)
);

CREATE TABLE IF NOT EXISTS alert_threshold (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    plot_id BIGINT NOT NULL,
    metric_code VARCHAR(32) NOT NULL,
    lower_limit DECIMAL(18,6),
    upper_limit DECIMAL(18,6),
    enabled BOOLEAN NOT NULL,
    FOREIGN KEY (plot_id) REFERENCES agri_plot(id),
    UNIQUE (plot_id, metric_code)
);

CREATE TABLE IF NOT EXISTS alert (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    plot_id BIGINT NOT NULL,
    device_id BIGINT NOT NULL,
    type VARCHAR(24) NOT NULL,
    level VARCHAR(16) NOT NULL,
    status VARCHAR(16) NOT NULL,
    message VARCHAR(300) NOT NULL,
    event_key VARCHAR(100) UNIQUE,
    occurred_at DATETIME(6) NOT NULL,
    recovered_at DATETIME(6),
    acknowledged_at DATETIME(6),
    resolved_at DATETIME(6),
    archived_at DATETIME(6),
    resolution VARCHAR(500),
    FOREIGN KEY (plot_id) REFERENCES agri_plot(id),
    FOREIGN KEY (device_id) REFERENCES device(id),
    INDEX idx_alert_scope (plot_id, status)
);

CREATE TABLE IF NOT EXISTS alert_action (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    alert_id BIGINT NOT NULL,
    operator_id BIGINT NOT NULL,
    action VARCHAR(16) NOT NULL,
    content VARCHAR(500),
    created_at DATETIME(6) NOT NULL,
    FOREIGN KEY (alert_id) REFERENCES alert(id)
);

INSERT IGNORE INTO agri_permission(code,name,type,parent_code) VALUES
    ('device:write','维护设备档案','BUTTON','device:read'),
    ('device:lock','设置安全锁','BUTTON','device:read'),
    ('alert:write','确认与处置告警','BUTTON','alert:read'),
    ('alert:threshold','维护告警阈值','MENU',NULL),
    ('dashboard:read','工作台','MENU',NULL),
    ('report:read','环境报表','MENU',NULL),
    ('screen:read','可视化大屏','MENU',NULL);

INSERT IGNORE INTO agri_role_permission(role_id,permission_code) VALUES
    (1,'device:write'), (1,'device:lock'), (1,'alert:write'), (1,'alert:threshold'),
    (1,'dashboard:read'), (1,'report:read'), (1,'screen:read'),
    (2,'device:write'), (2,'device:lock'), (2,'alert:write'), (2,'alert:threshold'),
    (2,'dashboard:read'), (2,'report:read'), (2,'screen:read'),
    (3,'dashboard:read'), (3,'report:read'),
    (4,'dashboard:read'), (4,'report:read'), (4,'screen:read');
