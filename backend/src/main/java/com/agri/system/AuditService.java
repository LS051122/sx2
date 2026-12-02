package com.agri.system;

import com.agri.common.Paging;
import com.agri.common.Paging.PageResult;
import com.agri.common.Times;
import com.agri.data.AuditMapper;
import com.agri.data.Tables.Audit;
import com.agri.data.Values.AuditResult;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import java.time.Clock;
import java.time.OffsetDateTime;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionTemplate;

import static com.agri.data.Values.RoleCode.ADMIN;

@Service
@RequiredArgsConstructor
@Slf4j
public class AuditService {
    private final AuditMapper mapper;
    private final Access access;
    private final Clock clock;
    private final ApplicationEventPublisher events;
    private final PlatformTransactionManager transactions;

    public void record(long operatorId, String operation, String targetType, long targetId) {
        record(new Operation(operatorId, operation, targetType, targetId));
    }

    public void record(Operation operation) {
        insert(operation, AuditResult.SUCCESS);
    }

    public Operation recordOnRollback(long operatorId, String operation, String targetType, long targetId) {
        var entry = new Operation(operatorId, operation, targetType, targetId);
        events.publishEvent(entry);
        return entry;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_ROLLBACK)
    public void recordFailure(Operation operation) {
        var transaction = new TransactionTemplate(transactions);
        transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        try {
            transaction.executeWithoutResult(status -> insert(operation, AuditResult.FAILED));
        } catch (RuntimeException error) {
            log.warn("失败审计写入异常: operation={}, targetId={}, error={}", operation.operation(),
                    operation.targetId(), error.getClass().getSimpleName());
        }
    }

    private void insert(Operation operation, AuditResult result) {
        var entry = new Audit();
        entry.setOperatorId(operation.operatorId());
        entry.setOperation(operation.operation());
        entry.setTargetType(operation.targetType());
        entry.setTargetId(operation.targetId());
        entry.setResult(result);
        entry.setCreatedAt(Times.now(clock));
        mapper.insert(entry);
    }

    public PageResult<View> page(Paging paging, Long operatorId) {
        access.require("audit:read", ADMIN);
        var query = new QueryWrapper<Audit>().eq(operatorId != null, "operator_id", operatorId)
                .like(paging.hasKeyword(), "operation", paging.keyword())
                .orderByDesc("created_at", "id");
        return PageResult.map(mapper.selectPage(paging.page(), query), entry -> new View(entry.getId(),
                entry.getOperatorId(), entry.getOperation(), entry.getTargetType(), entry.getTargetId(),
                entry.getResult(), Times.api(entry.getCreatedAt())));
    }

    public record View(long id, long operatorId, String operation, String targetType, long targetId,
                       AuditResult result, OffsetDateTime createdAt) {}

    public record Operation(long operatorId, String operation, String targetType, long targetId) {}
}
