package com.agri.mapper;

import com.agri.common.ApiException;
import java.util.List;
import org.springframework.jdbc.BadSqlGrammarException;
import org.springframework.stereotype.Repository;

import static com.agri.mapper.AgriStore.args;

@Repository
public class TraceDeviceLookup {
    private final AgriStore db;

    public TraceDeviceLookup(AgriStore db) {
        this.db = db;
    }

    public void requireDevicesOnPlot(List<Long> devices, long plot) {
        if (devices.isEmpty()) {
            return;
        }
        try {
            if (db.count("SELECT COUNT(*) FROM device WHERE id IN (:ids) AND plot_id=:plot",
                    args("ids", devices, "plot", plot)) != devices.size()) {
                throw ApiException.invalid("关联设备不存在或不属于该地块");
            }
        } catch (BadSqlGrammarException ex) {
            String state = ex.getSQLException().getSQLState();
            if ("42S02".equals(state) || "42S22".equals(state)) {
                throw ApiException.conflict("物联网设备档案尚未接入，暂不能关联设备");
            }
            throw ex;
        }
    }

    public void requireUnusedPlot(long plot) {
        try {
            if (db.count("SELECT COUNT(*) FROM device WHERE plot_id=:plot", args("plot", plot)) > 0) {
                throw ApiException.conflict("地块已关联设备");
            }
        } catch (BadSqlGrammarException ex) {
            if (!"42S02".equals(ex.getSQLException().getSQLState())) {
                throw ex;
            }
        }
    }
}
