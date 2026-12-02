package com.agri.service;

import com.agri.common.ApiException;
import com.agri.common.PageResult;
import com.agri.mapper.AgriStore;
import com.agri.mapper.FarmTaskMapper;
import com.agri.mapper.FarmTaskMapper.State;
import com.agri.mapper.TraceDeviceLookup;
import com.agri.security.Actor;
import com.agri.security.AuthService;
import com.agri.security.RoleCode;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import static com.agri.mapper.AgriStore.args;

@Service
public class AgricultureService {
    public static final long MAX_ID = 9007199254740991L;
    private static final String PLOT_COLUMNS = "id,name,crop_type,area,location,longitude,latitude,farmer_id,status,created_at,updated_at";
    private static final String TASK_COLUMNS = """
            id,title,plot_id,type,planned_start,planned_end,description,status,assignee_id,actual_start,actual_end,work_hours,result
            """;
    private static final String PLOT = "SELECT " + PLOT_COLUMNS + " FROM agri_plot WHERE id=:id";
    private static final String TASK = "SELECT " + TASK_COLUMNS + " FROM agri_task WHERE id=:id";
    private final AgriStore db;
    private final AuthService auth;
    private final TraceDeviceLookup devices;
    private final FarmTaskMapper taskMapper;

    public AgricultureService(AgriStore db, AuthService auth, TraceDeviceLookup devices, FarmTaskMapper taskMapper) {
        this.db = db;
        this.auth = auth;
        this.devices = devices;
        this.taskMapper = taskMapper;
    }

    public enum TaskType { IRRIGATION, FERTILIZATION, PEST_CONTROL, INSPECTION, HARVEST }
    public enum TaskStatus { DRAFT, ASSIGNED, IN_PROGRESS, COMPLETED, CANCELLED }

    public record PlotInput(@NotBlank @Size(max = 50) String name, @NotBlank @Size(max = 50) String cropType,
                            @NotNull @Positive @Digits(integer = 14, fraction = 2) BigDecimal area,
                            @NotBlank @Size(max = 200) String location,
                            @DecimalMin("-180") @DecimalMax("180") BigDecimal longitude,
                            @DecimalMin("-90") @DecimalMax("90") BigDecimal latitude,
                            @NotNull @Positive @Max(MAX_ID) Long farmerId) {}

    public record TaskInput(@NotBlank @Size(max = 100) String title, @NotNull @Positive @Max(MAX_ID) Long plotId,
                            @NotNull TaskType type, @NotNull OffsetDateTime plannedStart, @NotNull OffsetDateTime plannedEnd,
                            @NotBlank @Size(max = 1000) String description) {}

    public record AssignInput(@NotNull @Positive @Max(MAX_ID) Long assigneeId) {}
    public record CompleteInput(@NotNull @Positive @DecimalMax("24") @Digits(integer = 2, fraction = 1) BigDecimal workHours,
                                @NotBlank @Size(max = 1000) String result) {}
    public record ReasonInput(@NotBlank @Size(max = 500) String reason) {}

    public PageResult<Map<String, Object>> plots(Actor actor, PageResult.Request page, Long plotId) {
        var params = filter(actor, page, plotId);
        return db.page(PLOT_COLUMNS, """
                FROM agri_plot WHERE (:plot IS NULL OR id=:plot)
                AND (LOWER(name) LIKE :keyword ESCAPE '!' OR LOWER(crop_type) LIKE :keyword ESCAPE '!')
                """ + scope(actor, "id"), "id DESC", params, page);
    }

    public Map<String, Object> plot(Actor actor, long id) {
        var plot = db.require(PLOT, args("id", id), "地块不存在");
        actor.requirePlot(id);
        return plot;
    }

    @Transactional
    public long createPlot(Actor actor, PlotInput input) {
        db.lockWrites();
        requireFarmer(input.farmerId());
        var params = plotArgs(input);
        long id = db.insert("""
                INSERT INTO agri_plot(name,crop_type,area,location,longitude,latitude,farmer_id,status,created_at,updated_at)
                VALUES(:name,:crop,:area,:location,:longitude,:latitude,:farmer,'NORMAL',:now,:now)
                """, params);
        db.audit(actor.id(), "plot:create", "plot", id);
        return id;
    }

    @Transactional
    public void updatePlot(Actor actor, long id, PlotInput input) {
        db.lockWrites();
        plot(actor, id);
        requireFarmer(input.farmerId());
        var params = plotArgs(input);
        params.put("id", id);
        db.write("""
                UPDATE agri_plot SET name=:name,crop_type=:crop,area=:area,location=:location,longitude=:longitude,
                latitude=:latitude,farmer_id=:farmer,updated_at=:now WHERE id=:id
                """, params);
        db.audit(actor.id(), "plot:update", "plot", id);
    }

    @Transactional
    public void deletePlot(Actor actor, long id) {
        db.lockWrites();
        plot(actor, id);
        devices.requireUnusedPlot(id);
        db.write("DELETE FROM agri_plot WHERE id=:id", args("id", id));
        db.audit(actor.id(), "plot:delete", "plot", id);
    }

    public PageResult<Map<String, Object>> tasks(Actor actor, PageResult.Request page, Long plotId, TaskStatus status) {
        var params = filter(actor, page, plotId);
        params.put("status", status == null ? null : status.name());
        String visibility = scope(actor, "plot_id");
        if (actor.role() == RoleCode.FARMER) {
            visibility += " AND assignee_id=:actor";
        }
        return db.page(TASK_COLUMNS, """
                FROM agri_task WHERE (:plot IS NULL OR plot_id=:plot)
                AND (:status IS NULL OR status=:status)
                AND LOWER(title) LIKE :keyword ESCAPE '!'
                """ + visibility, "id DESC", params, page);
    }

    public Map<String, Object> task(Actor actor, long id) {
        var task = db.require(TASK, args("id", id), "工单不存在");
        requireTaskAccess(actor, ((Number) task.get("plotId")).longValue(), (Long) task.get("assigneeId"));
        return task;
    }

    @Transactional
    public long createTask(Actor actor, TaskInput input) {
        db.lockWrites();
        plot(actor, input.plotId());
        long id = db.insert("""
                INSERT INTO agri_task(title,plot_id,type,planned_start,planned_end,description,status)
                VALUES(:title,:plot,:type,:start,:end,:description,'DRAFT')
                """, taskArgs(input));
        db.audit(actor.id(), "task:create", "task", id);
        return id;
    }

    @Transactional
    public void updateTask(Actor actor, long id, TaskInput input) {
        db.lockWrites();
        var previous = lockedTask(actor, id);
        requireStatus(previous, TaskStatus.DRAFT);
        if (previous.plotId() != input.plotId() && db.count(
                "SELECT COUNT(*) FROM agri_trace_task WHERE task_id=:id", args("id", id)) > 0) {
            throw ApiException.conflict("已关联溯源的农事工单不能更换地块");
        }
        plot(actor, input.plotId());
        var params = taskArgs(input);
        params.put("id", id);
        db.write("""
                UPDATE agri_task SET title=:title,plot_id=:plot,type=:type,planned_start=:start,planned_end=:end,
                description=:description WHERE id=:id
                """, params);
        db.audit(actor.id(), "task:update", "task", id);
    }

    @Transactional
    public void assign(Actor actor, long id, AssignInput input) {
        db.lockWrites();
        var task = lockedTask(actor, id);
        if (task.status() == TaskStatus.ASSIGNED && input.assigneeId().equals(task.assigneeId())) {
            return;
        }
        requireStatus(task, TaskStatus.DRAFT);
        requireFarmer(input.assigneeId());
        if (!auth.plotIds(input.assigneeId()).contains(task.plotId())) {
            throw ApiException.conflict("被派发农户未获该地块授权");
        }
        db.write("UPDATE agri_task SET status='ASSIGNED',assignee_id=:farmer WHERE id=:id",
                args("id", id, "farmer", input.assigneeId()));
        db.audit(actor.id(), "task:assign", "task", id);
    }

    @Transactional
    public void start(Actor actor, long id) {
        var task = lockedTask(actor, id);
        if (task.status() == TaskStatus.IN_PROGRESS || task.status() == TaskStatus.COMPLETED) {
            return;
        }
        requireStatus(task, TaskStatus.ASSIGNED);
        db.write("UPDATE agri_task SET status='IN_PROGRESS',actual_start=:now WHERE id=:id",
                args("id", id, "now", AgriStore.now()));
        db.audit(actor.id(), "task:start", "task", id);
    }

    @Transactional
    public void complete(Actor actor, long id, CompleteInput input) {
        var task = lockedTask(actor, id);
        if (task.status() == TaskStatus.COMPLETED && input.workHours().compareTo(task.workHours()) == 0
                && input.result().equals(task.result())) {
            return;
        }
        requireStatus(task, TaskStatus.IN_PROGRESS);
        LocalDateTime end = AgriStore.now();
        BigDecimal workedSeconds = input.workHours().multiply(BigDecimal.valueOf(3600));
        if (workedSeconds.compareTo(BigDecimal.valueOf(Duration.between(task.actualStart(), end).getSeconds())) > 0) {
            throw ApiException.invalid("填报工时不能超过实际执行时长");
        }
        db.write("""
                UPDATE agri_task SET status='COMPLETED',actual_end=:now,work_hours=:hours,result=:result WHERE id=:id
                """, args("id", id, "now", end, "hours", input.workHours(), "result", input.result()));
        db.audit(actor.id(), "task:complete", "task", id);
    }

    @Transactional
    public void cancel(Actor actor, long id, ReasonInput input) {
        var task = lockedTask(actor, id);
        if (task.status() == TaskStatus.CANCELLED) {
            if (input.reason().equals(task.cancelReason())) {
                return;
            }
            throw ApiException.conflict("工单已按其他原因取消");
        }
        if (task.status() == TaskStatus.COMPLETED) {
            throw ApiException.conflict("工单当前状态不允许取消");
        }
        db.write("UPDATE agri_task SET status='CANCELLED',cancel_reason=:reason WHERE id=:id",
                args("id", id, "reason", input.reason()));
        db.audit(actor.id(), "task:cancel", "task", id);
    }

    private State lockedTask(Actor actor, long id) {
        State task = taskMapper.lock(id);
        if (task == null) {
            throw ApiException.missing("工单不存在");
        }
        requireTaskAccess(actor, task.plotId(), task.assigneeId());
        return task;
    }

    private static void requireTaskAccess(Actor actor, long plotId, Long assigneeId) {
        actor.requirePlot(plotId);
        if (actor.role() == RoleCode.FARMER && !Long.valueOf(actor.id()).equals(assigneeId)) {
            throw ApiException.forbidden();
        }
    }

    private void requireFarmer(long id) {
        if (db.count("""
                SELECT COUNT(*) FROM agri_user u JOIN agri_role r ON r.id=u.role_id
                WHERE u.id=:id AND u.enabled=TRUE AND r.code='FARMER'
                """, args("id", id)) != 1) {
            throw ApiException.invalid("请选择启用的农户账号");
        }
    }

    private static void requireStatus(State task, TaskStatus expected) {
        if (task.status() != expected) {
            throw ApiException.conflict("工单当前状态不允许执行此操作");
        }
    }

    public static Map<String, Object> filter(Actor actor, PageResult.Request page, Long plotId) {
        if (plotId != null) {
            actor.requirePlot(plotId);
        }
        return args("actor", actor.id(), "keyword", page.pattern().toLowerCase(Locale.ROOT), "plot", plotId,
                "allowedPlots", actor.plotIds().isEmpty() ? List.of(-1L) : actor.plotIds());
    }

    public static String scope(Actor actor, String column) {
        return actor.admin() ? "" : " AND " + column + " IN (:allowedPlots)";
    }

    private static Map<String, Object> plotArgs(PlotInput input) {
        if ((input.longitude() == null) != (input.latitude() == null)) {
            throw ApiException.invalid("经纬度应同时填写或同时留空");
        }
        return args("name", input.name(), "crop", input.cropType(), "area", input.area(), "location", input.location(),
                "longitude", input.longitude(), "latitude", input.latitude(), "farmer", input.farmerId(), "now", AgriStore.now());
    }

    private static Map<String, Object> taskArgs(TaskInput input) {
        if (!input.plannedEnd().isAfter(input.plannedStart())) {
            throw ApiException.invalid("计划结束时间必须晚于开始时间");
        }
        return args("title", input.title(), "plot", input.plotId(), "type", input.type().name(),
                "start", input.plannedStart().atZoneSameInstant(AgriStore.CHINA).toLocalDateTime(),
                "end", input.plannedEnd().atZoneSameInstant(AgriStore.CHINA).toLocalDateTime(), "description", input.description());
    }
}
