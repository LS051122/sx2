CREATE TABLE sys_role (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    name VARCHAR(30) NOT NULL,
    code VARCHAR(20) NOT NULL UNIQUE
);

CREATE TABLE sys_permission (
    code VARCHAR(80) PRIMARY KEY,
    name VARCHAR(50) NOT NULL,
    type VARCHAR(10) NOT NULL,
    parent_code VARCHAR(80) NULL,
    FOREIGN KEY (parent_code) REFERENCES sys_permission(code)
);

CREATE TABLE sys_role_permission (
    role_id BIGINT NOT NULL,
    permission_code VARCHAR(80) NOT NULL,
    PRIMARY KEY (role_id, permission_code),
    FOREIGN KEY (role_id) REFERENCES sys_role(id) ON DELETE CASCADE,
    FOREIGN KEY (permission_code) REFERENCES sys_permission(code)
);

CREATE TABLE sys_user (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    username VARCHAR(32) NOT NULL UNIQUE,
    real_name VARCHAR(50) NOT NULL,
    role_id BIGINT NOT NULL,
    enabled BOOLEAN NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    created_at DATETIME(6) NOT NULL,
    FOREIGN KEY (role_id) REFERENCES sys_role(id)
);

CREATE TABLE park (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    name VARCHAR(100) NOT NULL
);

CREATE TABLE plot (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    park_id BIGINT NOT NULL DEFAULT 1,
    name VARCHAR(50) NOT NULL,
    crop_type VARCHAR(50) NOT NULL,
    area DECIMAL(14,2) NOT NULL CHECK (area > 0),
    location VARCHAR(200) NOT NULL,
    longitude DECIMAL(18,15) NULL CHECK (longitude BETWEEN -180 AND 180),
    latitude DECIMAL(18,15) NULL CHECK (latitude BETWEEN -90 AND 90),
    farmer_id BIGINT NOT NULL,
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    CHECK ((longitude IS NULL) = (latitude IS NULL)),
    FOREIGN KEY (park_id) REFERENCES park(id),
    FOREIGN KEY (farmer_id) REFERENCES sys_user(id)
);

CREATE TABLE sys_user_plot (
    user_id BIGINT NOT NULL,
    plot_id BIGINT NOT NULL,
    PRIMARY KEY (user_id, plot_id),
    FOREIGN KEY (user_id) REFERENCES sys_user(id) ON DELETE CASCADE,
    FOREIGN KEY (plot_id) REFERENCES plot(id) ON DELETE CASCADE
);

CREATE TABLE device (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    code VARCHAR(50) NOT NULL UNIQUE,
    name VARCHAR(50) NOT NULL,
    plot_id BIGINT NOT NULL,
    type VARCHAR(12) NOT NULL,
    metric_codes JSON NOT NULL,
    run_status VARCHAR(12) NOT NULL,
    locked BOOLEAN NOT NULL DEFAULT FALSE,
    lock_reason VARCHAR(200) NULL,
    last_seen_at DATETIME(6) NULL,
    last_source VARCHAR(30) NULL,
    UNIQUE KEY uq_device_plot (id, plot_id),
    KEY idx_device_plot (plot_id, id),
    FOREIGN KEY (plot_id) REFERENCES plot(id)
);

CREATE TABLE device_metric (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    device_id BIGINT NOT NULL,
    metric_code VARCHAR(30) NOT NULL,
    value DECIMAL(24,9) NULL,
    unit VARCHAR(10) NOT NULL,
    collected_at DATETIME(6) NOT NULL,
    quality VARCHAR(10) NOT NULL,
    source VARCHAR(30) NOT NULL,
    UNIQUE KEY uq_metric_sample (device_id, metric_code, collected_at),
    KEY idx_metric_trend (metric_code, collected_at, device_id),
    FOREIGN KEY (device_id) REFERENCES device(id)
);

CREATE TABLE control_command (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    device_id BIGINT NOT NULL,
    action VARCHAR(10) NOT NULL,
    request_id CHAR(36) NOT NULL,
    status VARCHAR(10) NOT NULL,
    reason VARCHAR(200) NULL,
    operator_id BIGINT NOT NULL,
    created_at DATETIME(6) NOT NULL,
    finished_at DATETIME(6) NULL,
    receipt_source VARCHAR(30) NULL,
    UNIQUE KEY uq_command_request (operator_id, device_id, request_id),
    KEY idx_command_pending (status, created_at),
    KEY idx_command_device (device_id, id),
    FOREIGN KEY (device_id) REFERENCES device(id),
    FOREIGN KEY (operator_id) REFERENCES sys_user(id)
);

CREATE TABLE farm_task (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    title VARCHAR(100) NOT NULL,
    plot_id BIGINT NOT NULL,
    type VARCHAR(20) NOT NULL,
    planned_start DATETIME(6) NOT NULL,
    planned_end DATETIME(6) NOT NULL,
    description VARCHAR(1000) NOT NULL,
    status VARCHAR(15) NOT NULL,
    assignee_id BIGINT NULL,
    actual_start DATETIME(6) NULL,
    actual_end DATETIME(6) NULL,
    work_hours DECIMAL(3,1) NULL CHECK (work_hours > 0 AND work_hours <= 24),
    result VARCHAR(1000) NULL,
    cancel_reason VARCHAR(500) NULL,
    CHECK (planned_end > planned_start),
    KEY idx_task_plot_status (plot_id, status, id),
    FOREIGN KEY (plot_id) REFERENCES plot(id),
    FOREIGN KEY (assignee_id) REFERENCES sys_user(id)
);

CREATE TABLE alert_threshold (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    plot_id BIGINT NOT NULL,
    metric_code VARCHAR(30) NOT NULL,
    lower_limit DECIMAL(24,9) NULL,
    upper_limit DECIMAL(24,9) NULL,
    enabled BOOLEAN NOT NULL,
    CHECK (lower_limit IS NOT NULL OR upper_limit IS NOT NULL),
    CHECK (lower_limit IS NULL OR upper_limit IS NULL OR lower_limit <= upper_limit),
    UNIQUE KEY uq_threshold_plot_metric (plot_id, metric_code),
    FOREIGN KEY (plot_id) REFERENCES plot(id)
);

CREATE TABLE alert (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    plot_id BIGINT NOT NULL,
    device_id BIGINT NOT NULL,
    metric_code VARCHAR(30) NULL,
    type VARCHAR(20) NOT NULL,
    level VARCHAR(12) NOT NULL,
    status VARCHAR(15) NOT NULL,
    message VARCHAR(300) NOT NULL,
    occurred_at DATETIME(6) NOT NULL,
    recovered_at DATETIME(6) NULL,
    acknowledged_at DATETIME(6) NULL,
    resolved_at DATETIME(6) NULL,
    archived_at DATETIME(6) NULL,
    resolution VARCHAR(500) NULL,
    active_event VARCHAR(30) GENERATED ALWAYS AS (
        CASE WHEN recovered_at IS NULL THEN COALESCE(metric_code, '') ELSE NULL END
    ) STORED,
    UNIQUE KEY uq_alert_active (device_id, type, active_event),
    KEY idx_alert_plot_status_time (plot_id, status, occurred_at, id),
    FOREIGN KEY (device_id, plot_id) REFERENCES device(id, plot_id)
);

CREATE TABLE audit_log (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    operator_id BIGINT NOT NULL,
    operation VARCHAR(80) NOT NULL,
    target_type VARCHAR(50) NOT NULL,
    target_id BIGINT NOT NULL,
    result VARCHAR(10) NOT NULL,
    created_at DATETIME(6) NOT NULL,
    KEY idx_audit_operator_time (operator_id, created_at, id),
    FOREIGN KEY (operator_id) REFERENCES sys_user(id)
);
