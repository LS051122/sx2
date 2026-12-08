package com.agri.service;

import com.agri.common.ApiException;
import com.agri.common.PageResult;
import com.agri.mapper.AgriStore;
import com.agri.security.Actor;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import static com.agri.mapper.AgriStore.args;
import static com.agri.service.AgricultureService.filter;
import static com.agri.service.AgricultureService.scope;
import static com.agri.service.IoTModels.*;

@Service
public class ControlService {
    private static final String COMMAND_COLUMNS = """
            c.id,c.device_id,c.action,c.request_id,c.status,c.reason,c.operator_id,c.created_at,c.finished_at
            """;
    private static final String COMMANDS = " FROM control_command c JOIN device d ON d.id=c.device_id ";
    private final AgriStore db;
    private final DeviceService devices;
    private final ObjectMapper json;

    public ControlService(AgriStore db, DeviceService devices, ObjectMapper json) {
        this.db = db;
        this.devices = devices;
        this.json = json;
    }

    public PageResult<Map<String, Object>> commands(Actor actor, PageResult.Request page, Long device) {
        if (device != null) {
            devices.device(actor, device);
        }
        var params = filter(actor, page, null);
        params.put("device", device);
        return db.page(COMMAND_COLUMNS, COMMANDS + """
                WHERE (:device IS NULL OR c.device_id=:device)
                AND (LOWER(d.name) LIKE :keyword ESCAPE '!' OR LOWER(d.code) LIKE :keyword ESCAPE '!'
                    OR LOWER(c.action) LIKE :keyword ESCAPE '!')
                """ + scope(actor, "d.plot_id") + ownCommands(actor), "c.id DESC", params, page);
    }

    public Map<String, Object> command(Actor actor, long id) {
        var row = db.require("SELECT " + COMMAND_COLUMNS + ",d.plot_id" + COMMANDS + " WHERE c.id=:id",
                args("id", id), "控制命令不存在");
        actor.requirePlot(DeviceService.plotId(row));
        if (actor.role() == com.agri.security.RoleCode.FARMER && ((Number) row.get("operatorId")).longValue() != actor.id()) {
            throw ApiException.forbidden();
        }
        row.remove("plotId");
        return row;
    }

    @Transactional
    public Map<String, Object> control(Actor actor, long deviceId, ControlInput input) {
        db.lockWrites();
        return submit(actor, devices.device(actor, deviceId), input.action(), input.requestId());
    }

    @Transactional
    public BatchResult batch(Actor actor, BatchInput input) {
        if (new HashSet<>(input.deviceIds()).size() != input.deviceIds().size()) {
            throw ApiException.invalid("批量控制设备不能重复");
        }
        db.lockWrites();
        var devicesInScope = new HashMap<Long, Map<String, Object>>();
        var rejected = new HashMap<Long, String>();
        int forbidden = 0;
        for (long id : input.deviceIds()) {
            try {
                devicesInScope.put(id, devices.device(actor, id));
            } catch (ApiException ex) {
                if (ex.status().value() == 403) {
                    forbidden++;
                }
                rejected.put(id, ex.getMessage());
            }
        }
        if (forbidden == input.deviceIds().size()) {
            throw ApiException.forbidden();
        }
        String ids = input.deviceIds().stream().sorted().map(String::valueOf).collect(java.util.stream.Collectors.joining(","));
        var params = args("actor", actor.id(), "request", input.requestId().toString(), "action", input.action().name(), "ids", ids);
        var previous = db.optional("""
                SELECT action,device_ids,result_json FROM control_batch WHERE operator_id=:actor AND request_id=:request
                """, params);
        if (previous.isPresent()) {
            var row = previous.get();
            if (!row.get("action").equals(input.action().name()) || !row.get("deviceIds").equals(ids)) {
                throw ApiException.conflict("该请求号已用于其他批量操作");
            }
            var result = readBatch((String) row.get("resultJson"));
            return new BatchResult(result.batchId(), result.results().stream().map(item -> rejected.containsKey(item.deviceId())
                    ? new BatchItem(item.deviceId(), false, null, rejected.get(item.deviceId())) : item).toList());
        }
        var results = new ArrayList<BatchItem>();
        for (long id : input.deviceIds()) {
            if (rejected.containsKey(id)) {
                results.add(new BatchItem(id, false, null, rejected.get(id)));
                continue;
            }
            try {
                var command = submit(actor, devicesInScope.get(id), input.action(), input.requestId());
                results.add(new BatchItem(id, true, ((Number) command.get("id")).longValue(), "已受理，请查看命令结果"));
            } catch (ApiException ex) {
                results.add(new BatchItem(id, false, null, ex.getMessage()));
            }
        }
        var result = new BatchResult(UUID.randomUUID(), results);
        try {
            params.put("result", json.writeValueAsString(result));
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("无法保存批量结果", ex);
        }
        db.write("""
                INSERT INTO control_batch(operator_id,request_id,action,device_ids,result_json)
                VALUES(:actor,:request,:action,:ids,:result)
                """, params);
        return result;
    }

    private Map<String, Object> submit(Actor actor, Map<String, Object> device, Action action, UUID requestId) {
        var now = AgriStore.now();
        var params = args("actor", actor.id(), "device", device.get("id"), "action", action.name(),
                "request", requestId.toString(), "now", now, "deadline", now.minusSeconds(COMMAND_SECONDS));
        var previous = db.optional("SELECT " + COMMAND_COLUMNS + COMMANDS + """
                WHERE c.operator_id=:actor AND c.device_id=:device AND c.request_id=:request
                """, params);
        if (previous.isPresent()) {
            if (!previous.get().get("action").equals(action.name())) {
                throw ApiException.conflict("该请求号已用于其他启停操作");
            }
            return previous.get();
        }
        requireControllable((String) device.get("type"), (String) device.get("onlineStatus"),
                (String) device.get("runStatus"), (Boolean) device.get("locked"));
        if (db.count("""
                SELECT COUNT(*) FROM control_command WHERE device_id=:device AND status='PENDING' AND created_at>:deadline
                """, params) > 0) {
            throw ApiException.conflict("设备已有等待回执的命令");
        }
        long id = db.insert("""
                INSERT INTO control_command(device_id,operator_id,request_id,action,status,created_at)
                VALUES(:device,:actor,:request,:action,'PENDING',:now)
                """, params);
        db.audit(actor.id(), "device:control", "control_command", id);
        return command(actor, id);
    }

    @Transactional
    public List<Map<String, Object>> claim(String code) {
        db.lockWrites();
        var now = AgriStore.now();
        var params = args("code", code, "now", now, "deadline", now.minusSeconds(COMMAND_SECONDS),
                "cutoff", now.minusSeconds(ONLINE_SECONDS));
        var device = db.require("""
                SELECT type,run_status,locked,CASE WHEN last_seen_at>:cutoff THEN 'ONLINE' ELSE 'OFFLINE' END AS online_status
                FROM device WHERE code=:code
                """, params, "设备不存在");
        try {
            requireControllable((String) device.get("type"), (String) device.get("onlineStatus"),
                    (String) device.get("runStatus"), (Boolean) device.get("locked"));
        } catch (ApiException ex) {
            return List.of();
        }
        var queued = db.rows("""
                SELECT c.id,c.action,c.request_id FROM control_command c JOIN device d ON d.id=c.device_id
                WHERE d.code=:code AND c.status='PENDING' AND c.dispatched_at IS NULL AND c.created_at>:deadline
                ORDER BY c.id
                """, params);
        for (var command : queued) {
            db.write("UPDATE control_command SET dispatched_at=:now WHERE id=:id", args("now", now, "id", command.get("id")));
        }
        return queued;
    }

    @Transactional
    public void receipt(String code, long id, Receipt receipt) {
        db.lockWrites();
        var command = db.require("""
                SELECT c.device_id,c.status,c.created_at,c.dispatched_at,c.action,c.reason FROM control_command c
                JOIN device d ON d.id=c.device_id WHERE c.id=:id AND d.code=:code
                """, args("id", id, "code", code), "控制命令不存在");
        String status = receipt.success() ? "SUCCESS" : "FAILED";
        String reason = receipt.success() ? null : (receipt.reason() == null || receipt.reason().isBlank()
                ? "网关报告执行失败" : receipt.reason());
        if (status.equals(command.get("status")) && java.util.Objects.equals(reason, command.get("reason"))) {
            return;
        }
        var now = AgriStore.now();
        var created = ((java.time.OffsetDateTime) command.get("createdAt")).toLocalDateTime();
        if (!"PENDING".equals(command.get("status")) || command.get("dispatchedAt") == null
                || !created.plusSeconds(COMMAND_SECONDS).isAfter(now)) {
            throw ApiException.conflict("命令未下发、已结束或回执已超时");
        }
        db.write("UPDATE control_command SET status=:status,reason=:reason,finished_at=:now WHERE id=:id",
                args("id", id, "status", status, "reason", reason, "now", now));
        if (receipt.success()) {
            db.write("UPDATE device SET run_status=:status WHERE id=:id",
                    args("id", command.get("deviceId"), "status", "START".equals(command.get("action")) ? "RUNNING" : "STOPPED"));
        }
    }

    @Transactional
    public void expire() {
        db.lockWrites();
        LocalDateTime now = AgriStore.now();
        db.write("""
                UPDATE control_command SET status='TIMEOUT',reason='未收到网关回执，请现场核对设备状态',finished_at=:now
                WHERE status='PENDING' AND created_at<=:deadline
                """, args("now", now, "deadline", now.minusSeconds(COMMAND_SECONDS)));
    }

    private static void requireControllable(String type, String online, String status, boolean locked) {
        if ("SENSOR".equals(type)) {
            throw ApiException.conflict("传感器不支持启停");
        }
        if (!"ONLINE".equals(online)) {
            throw ApiException.conflict("设备离线");
        }
        if (locked) {
            throw ApiException.conflict("设备已安全锁定");
        }
        if ("FAULT".equals(status)) {
            throw ApiException.conflict("设备故障");
        }
    }

    private BatchResult readBatch(String result) {
        try {
            return json.readValue(result, BatchResult.class);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("无法读取批量控制结果", ex);
        }
    }

    private static String ownCommands(Actor actor) {
        return actor.role() == com.agri.security.RoleCode.FARMER ? " AND c.operator_id=:actor" : "";
    }
}
