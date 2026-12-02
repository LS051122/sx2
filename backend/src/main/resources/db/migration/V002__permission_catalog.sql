INSERT INTO park (id, name) VALUES (1, '智慧农业示范园');

INSERT INTO sys_role (id, name, code)
VALUES (1, '管理员', 'ADMIN'), (2, '运维', 'OPS'), (3, '农户', 'FARMER');

INSERT INTO sys_permission (code, name, type, parent_code) VALUES
('system:read', '系统管理', 'MENU', NULL),
('plot:read', '地块档案', 'MENU', NULL),
('device:read', '设备监测', 'MENU', NULL),
('task:read', '农事工单', 'MENU', NULL),
('alert:read', '告警中心', 'MENU', NULL),
('dashboard:read', '工作台', 'MENU', NULL);

INSERT INTO sys_permission (code, name, type, parent_code) VALUES
('user:manage', '管理用户', 'BUTTON', 'system:read'),
('role:manage', '管理角色与权限', 'BUTTON', 'system:read'),
('audit:read', '查看审计', 'BUTTON', 'system:read'),
('plot:write', '维护地块', 'BUTTON', 'plot:read'),
('device:write', '维护设备', 'BUTTON', 'device:read'),
('device:control', '启停设备', 'BUTTON', 'device:read'),
('device:lock', '设置安全锁', 'BUTTON', 'device:read'),
('task:write', '建单、派单及取消', 'BUTTON', 'task:read'),
('task:execute', '执行本人被派工单', 'BUTTON', 'task:read'),
('alert:handle', '确认、处置及归档', 'BUTTON', 'alert:read'),
('threshold:manage', '维护阈值', 'BUTTON', 'alert:read');

INSERT INTO sys_role_permission (role_id, permission_code)
SELECT 1, code FROM sys_permission WHERE code <> 'task:execute';

INSERT INTO sys_role_permission (role_id, permission_code) VALUES
(2, 'plot:read'), (2, 'device:read'), (2, 'device:write'), (2, 'device:control'),
(2, 'device:lock'), (2, 'task:read'), (2, 'alert:read'), (2, 'alert:handle'),
(2, 'threshold:manage'), (2, 'dashboard:read'),
(3, 'plot:read'), (3, 'device:read'), (3, 'device:control'), (3, 'task:read'),
(3, 'task:execute'), (3, 'alert:read'), (3, 'dashboard:read');
