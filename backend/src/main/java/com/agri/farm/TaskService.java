package com.agri.farm;

import com.agri.common.BizException;
import com.agri.common.EntityLookup;
import com.agri.common.Paging;
import com.agri.common.Paging.PageResult;
import com.agri.common.ReasonInput;
import com.agri.common.Times;
import com.agri.data.RoleMapper;
import com.agri.data.TaskMapper;
import com.agri.data.UserMapper;
import com.agri.data.Tables.Task;
import com.agri.data.Values.TaskStatus;
import com.agri.system.Access;
import com.agri.system.AuditService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import static com.agri.data.Values.RoleCode.*;
import static com.agri.data.Values.TaskStatus.*;
import static com.agri.farm.FarmDtos.*;

@Service
@RequiredArgsConstructor
public class TaskService {
    private final TaskMapper tasks;
    private final PlotService plots;
    private final UserMapper users;
    private final RoleMapper roles;
    private final Access access;
    private final AuditService audit;
    private final Clock clock;

    public PageResult<TaskView> page(Paging paging, Long plotId, TaskStatus status) {
        var actor = access.require("task:read", ADMIN, OPS, FARMER, REGULATOR);
        var query = new QueryWrapper<Task>().eq(status != null, "status", status)
                .eq(actor.farmer(), "assignee_id", actor.id())
                .like(paging.hasKeyword(), "title", paging.keyword())
                .orderByDesc("planned_start", "id");
        actor.scope(query, "plot_id", plotId);
        return PageResult.map(tasks.selectPage(paging.page(), query), this::view);
    }

    public TaskView detail(long id) {
        var actor = access.require("task:read", ADMIN, OPS, FARMER, REGULATOR);
        var task = find(id, false);
        actor.checkPlot(task.getPlotId());
        if (actor.farmer()) {
            checkAssignee(task, actor.id());
        }
        return view(task);
    }

    @Transactional
    public long create(TaskInput input) {
        var actor = access.require("task:write", ADMIN);
        var task = new Task();
        apply(task, input);
        task.setStatus(DRAFT);
        tasks.insert(task);
        audit.record(actor.id(), "task:create", "TASK", task.getId());
        return task.getId();
    }

    @Transactional
    public void update(long id, TaskInput input) {
        var actor = access.require("task:write", ADMIN);
        var task = find(id, true);
        audit.recordOnRollback(actor.id(), "task:update", "TASK", id);
        requireState(task, DRAFT);
        apply(task, input);
        tasks.updateById(task);
        audit.record(actor.id(), "task:update", "TASK", id);
    }

    @Transactional
    public void assign(long id, AssignInput input) {
        var actor = access.require("task:write", ADMIN);
        roles.lockCatalog();
        var task = find(id, true);
        if (task.getStatus() == ASSIGNED && Objects.equals(task.getAssigneeId(), input.assigneeId())) {
            return;
        }
        audit.recordOnRollback(actor.id(), "task:assign", "TASK", id);
        requireState(task, DRAFT);
        if (!users.isEnabledFarmer(input.assigneeId()) ||
                !users.plots(input.assigneeId()).contains(task.getPlotId())) {
            throw BizException.badRequest("执行人必须是有该地块权限的启用农户");
        }
        task.setAssigneeId(input.assigneeId());
        change(task, ASSIGNED, actor.id(), "assign");
    }

    @Transactional
    public void start(long id) {
        var actor = access.require("task:execute", FARMER);
        var task = find(id, true);
        audit.recordOnRollback(actor.id(), "task:start", "TASK", id);
        actor.checkPlot(task.getPlotId());
        checkAssignee(task, actor.id());
        if (task.getStatus() == IN_PROGRESS) {
            return;
        }
        requireState(task, ASSIGNED);
        task.setActualStart(Times.now(clock));
        change(task, IN_PROGRESS, actor.id(), "start");
    }

    @Transactional
    public void complete(long id, CompleteInput input) {
        var actor = access.require("task:execute", FARMER);
        var task = find(id, true);
        audit.recordOnRollback(actor.id(), "task:complete", "TASK", id);
        actor.checkPlot(task.getPlotId());
        checkAssignee(task, actor.id());
        if (task.getStatus() == COMPLETED && task.getWorkHours().compareTo(input.workHours()) == 0 &&
                task.getResult().equals(input.result())) {
            return;
        }
        requireState(task, IN_PROGRESS);
        var now = Times.now(clock);
        var availableSeconds = BigDecimal.valueOf(Duration.between(task.getActualStart(), now).toSeconds());
        if (input.workHours().multiply(BigDecimal.valueOf(3600)).compareTo(availableSeconds) > 0) {
            throw BizException.badRequest("工时不能超过实际执行时长");
        }
        task.setActualEnd(now);
        task.setWorkHours(input.workHours());
        task.setResult(input.result());
        change(task, COMPLETED, actor.id(), "complete");
    }

    @Transactional
    public void cancel(long id, ReasonInput input) {
        var actor = access.require("task:write", ADMIN);
        var task = find(id, true);
        if (task.getStatus() == CANCELLED && input.reason().equals(task.getCancelReason())) {
            return;
        }
        audit.recordOnRollback(actor.id(), "task:cancel", "TASK", id);
        if (task.getStatus() == COMPLETED || task.getStatus() == CANCELLED) {
            throw BizException.conflict("该工单已结束，不能取消");
        }
        task.setCancelReason(input.reason());
        change(task, CANCELLED, actor.id(), "cancel");
    }

    private void change(Task task, TaskStatus status, long operatorId, String action) {
        task.setStatus(status);
        tasks.updateById(task);
        audit.record(operatorId, "task:" + action, "TASK", task.getId());
    }

    private void apply(Task task, TaskInput input) {
        if (!input.plannedEnd().isAfter(input.plannedStart())) {
            throw BizException.badRequest("计划结束时间必须晚于开始时间");
        }
        plots.find(input.plotId());
        task.setPlotId(input.plotId());
        task.setTitle(input.title());
        task.setType(input.type());
        task.setPlannedStart(Times.utc(input.plannedStart()));
        task.setPlannedEnd(Times.utc(input.plannedEnd()));
        task.setDescription(input.description());
    }

    private Task find(long id, boolean lock) {
        return EntityLookup.require(tasks, id, "工单", lock);
    }

    private void requireState(Task task, TaskStatus expected) {
        if (task.getStatus() != expected) {
            throw BizException.conflict("当前工单状态不允许此操作");
        }
    }

    private void checkAssignee(Task task, long actorId) {
        if (!Objects.equals(task.getAssigneeId(), actorId)) {
            throw BizException.forbidden();
        }
    }

    private TaskView view(Task task) {
        return new TaskView(task.getId(), task.getTitle(), task.getPlotId(), task.getType(),
                Times.api(task.getPlannedStart()), Times.api(task.getPlannedEnd()), task.getDescription(), task.getStatus(),
                task.getAssigneeId(), Times.api(task.getActualStart()), Times.api(task.getActualEnd()),
                task.getWorkHours(), task.getResult());
    }
}
