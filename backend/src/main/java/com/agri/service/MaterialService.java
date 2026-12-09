package com.agri.service;

import com.agri.common.ApiException;
import com.agri.common.PageResult;
import com.agri.mapper.AgriStore;
import com.agri.security.Actor;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import static com.agri.mapper.AgriStore.args;
import static com.agri.service.AgricultureService.MAX_ID;

@Service
public class MaterialService {
    private static final String MATERIAL = "SELECT id,name,unit,warning_stock,stock FROM agri_material WHERE id=:id";
    private static final String MOVEMENT_FIELDS = """
            m.id,m.material_id,m.plot_id,m.direction,m.quantity,m.reason,m.request_id,m.operator_id,m.created_at
            """;
    private final AgriStore db;
    private final AgricultureService agriculture;

    public MaterialService(AgriStore db, AgricultureService agriculture) {
        this.db = db;
        this.agriculture = agriculture;
    }

    public enum Direction { IN, OUT }

    public record MaterialInput(@NotBlank @Size(max = 50) String name, @NotBlank @Size(max = 10) String unit,
                                @NotNull @PositiveOrZero @Digits(integer = 18, fraction = 8) BigDecimal warningStock) {}

    public record MovementInput(@NotNull @Positive @Max(MAX_ID) Long materialId,
                                @NotNull @Positive @Max(MAX_ID) Long plotId, @NotNull Direction direction,
                                @NotNull @Positive @Digits(integer = 18, fraction = 8) BigDecimal quantity,
                                @NotBlank @Size(max = 200) String reason, @NotNull UUID requestId) {}

    public PageResult<Map<String, Object>> materials(Actor actor, PageResult.Request page, Long plotId) {
        return db.page("m.id,m.name,m.unit,m.warning_stock,m.stock", """
                FROM agri_material m WHERE LOWER(m.name) LIKE :keyword ESCAPE '!'
                AND (:plot IS NULL OR EXISTS (
                    SELECT 1 FROM agri_movement mv WHERE mv.material_id=m.id AND mv.plot_id=:plot
                ))
                """, "m.id DESC", AgricultureService.filter(actor, page, plotId), page);
    }

    public Map<String, Object> material(long id) {
        return db.require(MATERIAL, args("id", id), "农资不存在");
    }

    @Transactional
    public long create(Actor actor, MaterialInput input) {
        long id = db.insert("INSERT INTO agri_material(name,unit,warning_stock,stock) VALUES(:name,:unit,:warning,0)",
                materialArgs(input));
        db.audit(actor.id(), "material:create", "material", id);
        return id;
    }

    @Transactional
    public void update(Actor actor, long id, MaterialInput input) {
        Map<String, Object> material = db.require(MATERIAL + " FOR UPDATE", args("id", id), "农资不存在");
        if (!input.unit().equals(material.get("unit")) && db.count(
                "SELECT COUNT(*) FROM agri_movement WHERE material_id=:id", args("id", id)) > 0) {
            throw ApiException.conflict("已登记出入库的农资不能修改计量单位");
        }
        var params = materialArgs(input);
        params.put("id", id);
        db.write("UPDATE agri_material SET name=:name,unit=:unit,warning_stock=:warning WHERE id=:id", params);
        db.audit(actor.id(), "material:update", "material", id);
    }

    public PageResult<Map<String, Object>> movements(Actor actor, PageResult.Request page, Long plotId) {
        return db.page(MOVEMENT_FIELDS, """
                FROM agri_movement m JOIN agri_material a ON a.id=m.material_id
                WHERE (:plot IS NULL OR m.plot_id=:plot)
                AND (LOWER(a.name) LIKE :keyword ESCAPE '!' OR LOWER(m.reason) LIKE :keyword ESCAPE '!')
                """ + AgricultureService.scope(actor, "m.plot_id"), "m.id DESC",
                AgricultureService.filter(actor, page, plotId), page);
    }

    @Transactional
    public long move(Actor actor, MovementInput input) {
        if (!actor.admin() && input.direction() == Direction.IN) {
            throw ApiException.forbidden();
        }
        agriculture.plot(actor, input.plotId());
        db.values("SELECT id FROM agri_user WHERE id=:id FOR UPDATE", args("id", actor.id()), Long.class);
        var params = args("id", input.materialId(), "plot", input.plotId(), "actor", actor.id(),
                "dir", input.direction().name(), "quantity", input.quantity(), "reason", input.reason(),
                "request", input.requestId().toString(), "time", AgriStore.now());
        var previous = db.optional("SELECT " + MOVEMENT_FIELDS
                + " FROM agri_movement m WHERE m.operator_id=:actor AND m.request_id=:request FOR UPDATE", params);
        if (previous.isPresent()) {
            var existing = previous.get();
            if (!input.materialId().equals(existing.get("materialId")) || !input.plotId().equals(existing.get("plotId"))
                    || !input.direction().name().equals(existing.get("direction"))
                    || input.quantity().compareTo((BigDecimal) existing.get("quantity")) != 0
                    || !input.reason().equals(existing.get("reason"))) {
                throw ApiException.conflict("请求编号已用于其他出入库操作");
            }
            return ((Number) existing.get("id")).longValue();
        }
        var material = db.require(MATERIAL + " FOR UPDATE", params, "农资不存在");
        BigDecimal stock = (BigDecimal) material.get("stock");
        BigDecimal adjusted = input.direction() == Direction.IN ? stock.add(input.quantity()) : stock.subtract(input.quantity());
        if (adjusted.signum() < 0) {
            throw ApiException.conflict("库存不足");
        }
        params.put("stock", adjusted);
        db.write("UPDATE agri_material SET stock=:stock WHERE id=:id", params);
        long id = db.insert("""
                INSERT INTO agri_movement(material_id,plot_id,direction,quantity,reason,request_id,operator_id,created_at)
                VALUES(:id,:plot,:dir,:quantity,:reason,:request,:actor,:time)
                """, params);
        db.audit(actor.id(), "material:" + input.direction().name(), "movement", id);
        return id;
    }

    private static Map<String, Object> materialArgs(MaterialInput input) {
        return args("name", input.name(), "unit", input.unit(), "warning", input.warningStock());
    }
}
