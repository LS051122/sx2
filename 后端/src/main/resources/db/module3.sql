CREATE TABLE IF NOT EXISTS agri_role (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    code VARCHAR(24) NOT NULL,
    name VARCHAR(30) NOT NULL UNIQUE
);

CREATE TABLE IF NOT EXISTS agri_permission (
    code VARCHAR(80) PRIMARY KEY,
    name VARCHAR(50) NOT NULL,
    type VARCHAR(10) NOT NULL,
    parent_code VARCHAR(80)
);

CREATE TABLE IF NOT EXISTS agri_role_permission (
    role_id BIGINT NOT NULL,
    permission_code VARCHAR(80) NOT NULL,
    PRIMARY KEY (role_id, permission_code),
    FOREIGN KEY (role_id) REFERENCES agri_role(id),
    FOREIGN KEY (permission_code) REFERENCES agri_permission(code)
);

CREATE TABLE IF NOT EXISTS agri_user (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    username VARCHAR(32) NOT NULL UNIQUE,
    real_name VARCHAR(50) NOT NULL,
    role_id BIGINT NOT NULL,
    enabled BOOLEAN NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    created_at DATETIME(6) NOT NULL,
    FOREIGN KEY (role_id) REFERENCES agri_role(id)
);

CREATE TABLE IF NOT EXISTS agri_plot (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(50) NOT NULL,
    crop_type VARCHAR(50) NOT NULL,
    area DECIMAL(16,2) NOT NULL,
    location VARCHAR(200) NOT NULL,
    longitude DECIMAL(18,12),
    latitude DECIMAL(18,12),
    farmer_id BIGINT NOT NULL,
    status VARCHAR(16) NOT NULL,
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    FOREIGN KEY (farmer_id) REFERENCES agri_user(id)
);

CREATE TABLE IF NOT EXISTS agri_user_plot (
    user_id BIGINT NOT NULL,
    plot_id BIGINT NOT NULL,
    PRIMARY KEY (user_id, plot_id),
    FOREIGN KEY (user_id) REFERENCES agri_user(id) ON DELETE CASCADE,
    FOREIGN KEY (plot_id) REFERENCES agri_plot(id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS agri_session (
    jti VARCHAR(36) PRIMARY KEY,
    user_id BIGINT NOT NULL,
    expires_at BIGINT NOT NULL,
    CONSTRAINT fk_session_user FOREIGN KEY (user_id) REFERENCES agri_user(id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS agri_captcha (
    id VARCHAR(36) PRIMARY KEY,
    answer VARCHAR(6) NOT NULL,
    expires_at BIGINT NOT NULL
);

CREATE TABLE IF NOT EXISTS agri_guard (
    id BIGINT PRIMARY KEY
);

CREATE TABLE IF NOT EXISTS agri_audit (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    operator_id BIGINT NOT NULL,
    operation VARCHAR(80) NOT NULL,
    target_type VARCHAR(50) NOT NULL,
    target_id BIGINT NOT NULL,
    result VARCHAR(16) NOT NULL,
    created_at DATETIME(6) NOT NULL
);

CREATE TABLE IF NOT EXISTS agri_task (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    title VARCHAR(100) NOT NULL,
    plot_id BIGINT NOT NULL,
    type VARCHAR(24) NOT NULL,
    planned_start DATETIME(6) NOT NULL,
    planned_end DATETIME(6) NOT NULL,
    description VARCHAR(1000) NOT NULL,
    status VARCHAR(24) NOT NULL,
    assignee_id BIGINT,
    actual_start DATETIME(6),
    actual_end DATETIME(6),
    work_hours DECIMAL(4,1),
    result VARCHAR(1000),
    cancel_reason VARCHAR(500),
    FOREIGN KEY (plot_id) REFERENCES agri_plot(id),
    FOREIGN KEY (assignee_id) REFERENCES agri_user(id)
);

CREATE TABLE IF NOT EXISTS agri_material (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(50) NOT NULL,
    unit VARCHAR(10) NOT NULL,
    warning_stock DECIMAL(26,8) NOT NULL,
    stock DECIMAL(26,8) NOT NULL
);

CREATE TABLE IF NOT EXISTS agri_movement (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    material_id BIGINT NOT NULL,
    plot_id BIGINT NOT NULL,
    direction VARCHAR(3) NOT NULL,
    quantity DECIMAL(26,8) NOT NULL,
    reason VARCHAR(200) NOT NULL,
    request_id VARCHAR(36) NOT NULL,
    operator_id BIGINT NOT NULL,
    created_at DATETIME(6) NOT NULL,
    UNIQUE (operator_id, request_id),
    FOREIGN KEY (material_id) REFERENCES agri_material(id),
    FOREIGN KEY (plot_id) REFERENCES agri_plot(id),
    FOREIGN KEY (operator_id) REFERENCES agri_user(id)
);

CREATE TABLE IF NOT EXISTS agri_harvest (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    batch_no VARCHAR(50) NOT NULL UNIQUE,
    plot_id BIGINT NOT NULL,
    product_name VARCHAR(50) NOT NULL,
    harvest_date DATE NOT NULL,
    yield_kg DECIMAL(16,2) NOT NULL,
    FOREIGN KEY (plot_id) REFERENCES agri_plot(id)
);

CREATE TABLE IF NOT EXISTS agri_trace (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    trace_code VARCHAR(64) NOT NULL UNIQUE,
    harvest_id BIGINT NOT NULL,
    creator_id BIGINT NOT NULL,
    test_report_url VARCHAR(500) NOT NULL,
    description VARCHAR(1000) NOT NULL,
    status VARCHAR(16) NOT NULL,
    snapshot TEXT,
    revoke_reason VARCHAR(500),
    FOREIGN KEY (harvest_id) REFERENCES agri_harvest(id),
    FOREIGN KEY (creator_id) REFERENCES agri_user(id)
);

CREATE TABLE IF NOT EXISTS agri_trace_task (
    trace_id BIGINT NOT NULL,
    task_id BIGINT NOT NULL,
    PRIMARY KEY (trace_id, task_id),
    FOREIGN KEY (trace_id) REFERENCES agri_trace(id),
    FOREIGN KEY (task_id) REFERENCES agri_task(id)
);

CREATE TABLE IF NOT EXISTS agri_trace_device (
    trace_id BIGINT NOT NULL,
    device_id BIGINT NOT NULL,
    PRIMARY KEY (trace_id, device_id),
    FOREIGN KEY (trace_id) REFERENCES agri_trace(id)
);

INSERT IGNORE INTO agri_guard(id) VALUES (1);
INSERT IGNORE INTO agri_role(id,code,name) VALUES
    (1,'ADMIN','管理员'), (2,'OPS','运维人员'), (3,'FARMER','农户'), (4,'REGULATOR','监管人员');
INSERT IGNORE INTO agri_permission(code,name,type,parent_code) VALUES
    ('user:read','用户管理','MENU',NULL), ('user:write','维护用户','BUTTON','user:read'),
    ('role:read','角色权限','MENU',NULL), ('role:write','维护角色','BUTTON','role:read'),
    ('plot:read','地块管理','MENU',NULL), ('plot:write','维护地块','BUTTON','plot:read'),
    ('task:read','农事工单','MENU',NULL), ('task:write','维护和派发工单','BUTTON','task:read'),
    ('task:execute','执行工单','BUTTON','task:read'),
    ('material:read','农资管理','MENU',NULL), ('material:write','维护农资','BUTTON','material:read'),
    ('material:move','登记出入库','BUTTON','material:read'),
    ('harvest:read','采收批次','MENU',NULL), ('harvest:write','登记采收','BUTTON','harvest:read'),
    ('trace:read','溯源档案','MENU',NULL), ('trace:write','维护溯源档案','BUTTON','trace:read'),
    ('trace:publish','发布和撤回溯源','BUTTON','trace:read'),
    ('device:read','设备监测','MENU',NULL), ('device:control','设备启停','BUTTON','device:read'),
    ('alert:read','告警中心','MENU',NULL), ('audit:read','操作日志','MENU',NULL);
INSERT IGNORE INTO agri_role_permission(role_id, permission_code) VALUES
    (2,'plot:read'), (2,'task:read'), (2,'device:read'), (2,'device:control'), (2,'alert:read'),
    (3,'plot:read'), (3,'task:read'), (3,'task:execute'), (3,'material:read'), (3,'material:move'),
    (3,'harvest:read'), (3,'harvest:write'), (3,'trace:read'), (3,'trace:write'), (3,'device:read'),
    (3,'device:control'), (3,'alert:read'),
    (4,'plot:read'), (4,'task:read'), (4,'harvest:read'), (4,'trace:read'),
    (4,'device:read'), (4,'alert:read');
INSERT IGNORE INTO agri_role_permission(role_id, permission_code)
    SELECT 1, code FROM agri_permission;
