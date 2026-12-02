package com.agri.iot;

import com.agri.common.BizException;
import com.agri.common.EntityLookup;
import com.agri.common.Paging;
import com.agri.common.Paging.PageResult;
import com.agri.common.Times;
import com.agri.data.CommandMapper;
import com.agri.data.DeviceMapper;
import com.agri.data.Tables.Command;
import com.agri.system.Access;
import com.agri.system.AuditService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Locale;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import static com.agri.data.Values.Action.START;
import static com.agri.data.Values.CommandStatus.*;
import static com.agri.data.Values.DeviceType.SENSOR;
import static com.agri.data.Values.RoleCode.*;
import static com.agri.data.Values.RunStatus.*;
import static com.agri.iot.DeviceService.SIMULATOR_SOURCE;
import static com.agri.iot.IotDtos.*;

@Service
@RequiredArgsConstructor
public class ControlService {
    private final CommandMapper commands;
    private final DeviceMapper devices;
    private final DeviceService deviceService;
    private final AlertService alerts;
    private final Access access;
    private final AuditService audit;
    private final Clock clock;

    @Value("${agri.command-timeout}")
    private Duration commandTimeout;

    @Transactional
    public CommandView submit(long id, ControlInput input) {
        var actor = access.require("device:control", ADMIN, OPS, FARMER);
        var device = deviceService.find(id, true);
        audit.recordOnRollback(actor.id(), "device:control", "DEVICE", id);
        actor.checkPlot(device.getPlotId());
        var key = input.requestId().toLowerCase(Locale.ROOT);
        var now = Times.now(clock);
        expire(id, now);
        var existing = commands.selectOne(new QueryWrapper<Command>().eq("device_id", id)
                .eq("operator_id", actor.id()).eq("request_id", key));
        if (existing != null) {
            if (existing.getAction() != input.action()) {
                throw BizException.conflict("相同 requestId 已用于不同动作");
            }
            return view(existing, now);
        }
        if (device.getType() == SENSOR) {
            throw BizException.conflict("传感器不支持启停");
        }
        if (!deviceService.online(device, deviceService.heartbeatCutoff())) {
            throw BizException.conflict("设备离线");
        }
        if (device.getLocked()) {
            throw BizException.conflict("设备安全锁已启用");
        }
        if (device.getRunStatus() == FAULT) {
            throw BizException.conflict("设备故障");
        }
        rejectPending(id);
        var command = new Command();
        command.setDeviceId(id);
        command.setAction(input.action());
        command.setRequestId(key);
        command.setStatus(PENDING);
        command.setOperatorId(actor.id());
        command.setCreatedAt(now);
        commands.insert(command);
        audit.record(actor.id(), "device:control", "CONTROL_COMMAND", command.getId());
        return view(command, now);
    }

    @Transactional
    public void lock(long id, LockInput input) {
        var actor = access.require("device:lock", ADMIN, OPS);
        var device = deviceService.find(id, true);
        var operation = audit.recordOnRollback(actor.id(), input.locked() ? "device:lock" : "device:unlock", "DEVICE", id);
        actor.checkPlot(device.getPlotId());
        if (device.getLocked().equals(input.locked()) && input.reason().equals(device.getLockReason())) {
            return;
        }
        device.setLocked(input.locked());
        device.setLockReason(input.reason());
        devices.updateById(device);
        audit.record(operation);
    }

    public PageResult<CommandView> page(Paging paging, Long deviceId) {
        var actor = access.require("device:control", ADMIN, OPS, FARMER);
        if (deviceId != null) {
            actor.checkPlot(deviceService.find(deviceId, false).getPlotId());
        }
        var query = new QueryWrapper<Command>().eq(deviceId != null, "device_id", deviceId)
                .like(paging.hasKeyword(), "request_id", paging.keyword())
                .orderByDesc("created_at", "id");
        if (deviceId == null && !actor.isAdmin()) {
            var allowed = deviceService.authorizedIds(actor);
            if (allowed.isEmpty()) {
                query.apply("1 = 0");
            } else {
                query.in("device_id", allowed);
            }
        }
        var now = Times.now(clock);
        return PageResult.map(commands.selectPage(paging.page(), query), command -> view(command, now));
    }

    public CommandView detail(long id) {
        var actor = access.require("device:control", ADMIN, OPS, FARMER);
        var command = findCommand(id, false);
        actor.checkPlot(deviceService.find(command.getDeviceId(), false).getPlotId());
        return view(command, Times.now(clock));
    }

    @Transactional
    public void receipt(long id, Receipt input) {
        var current = findCommand(id, false);
        var device = deviceService.find(current.getDeviceId(), true);
        var command = findCommand(id, true);
        var now = Times.now(clock);
        var status = input.success() ? SUCCESS : FAILED;
        if (command.getStatus() == status && Objects.equals(command.getReason(), input.reason())) {
            return;
        }
        if (command.getStatus() != PENDING || !now.isBefore(command.getCreatedAt().plus(commandTimeout))) {
            throw BizException.conflict("命令已结束，不能变更回执");
        }
        command.setStatus(status);
        command.setReason(input.reason());
        command.setFinishedAt(now);
        command.setReceiptSource(SIMULATOR_SOURCE);
        commands.updateById(command);
        if (status == SUCCESS) {
            device.setRunStatus(command.getAction() == START ? RUNNING : STOPPED);
            deviceService.markSeen(device, now);
            alerts.observeFault(device, false, now);
        }
    }

    private void expire(long deviceId, LocalDateTime now) {
        commands.update(null, timeoutUpdate(now).eq("device_id", deviceId));
    }

    public void expirePending() {
        commands.update(null, timeoutUpdate(Times.now(clock)));
    }

    private UpdateWrapper<Command> timeoutUpdate(LocalDateTime now) {
        return new UpdateWrapper<Command>().eq("status", PENDING).le("created_at", now.minus(commandTimeout))
                .set("status", TIMEOUT).setSql("finished_at = TIMESTAMPADD(MICROSECOND, {0}, created_at)",
                        commandTimeout.toNanos() / 1000).set("reason", "等待设备回执超时");
    }

    private void rejectPending(long deviceId) {
        if (commands.exists(new QueryWrapper<Command>().eq("device_id", deviceId).eq("status", PENDING))) {
            throw BizException.conflict("设备有待回执命令");
        }
    }

    private Command findCommand(long id, boolean lock) {
        return EntityLookup.require(commands, id, "控制命令", lock);
    }

    private CommandView view(Command command, LocalDateTime now) {
        var deadline = command.getCreatedAt().plus(commandTimeout);
        var timedOut = command.getStatus() == PENDING && !now.isBefore(deadline);
        return new CommandView(command.getId(), command.getDeviceId(), command.getAction(), command.getRequestId(),
                timedOut ? TIMEOUT : command.getStatus(), timedOut ? "等待设备回执超时" : command.getReason(),
                command.getOperatorId(), Times.api(command.getCreatedAt()),
                Times.api(timedOut ? deadline : command.getFinishedAt()));
    }
}
