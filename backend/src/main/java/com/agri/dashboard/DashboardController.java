package com.agri.dashboard;

import com.agri.common.Result;
import com.agri.common.SafeId;
import com.agri.data.Values.MetricCode;
import java.time.OffsetDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/dashboard")
@RequiredArgsConstructor
public class DashboardController {
    private final DashboardService dashboard;

    @GetMapping("/summary")
    Result<DashboardService.Summary> summary(@RequestParam(required = false) @SafeId Long plotId) {
        return Result.ok(dashboard.summary(plotId));
    }

    @GetMapping("/trends")
    Result<List<DashboardService.TrendPoint>> trend(@RequestParam(required = false) @SafeId Long plotId,
                    @RequestParam MetricCode metricCode,
                    @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime startTime,
                    @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime endTime) {
        return Result.ok(dashboard.trend(plotId, metricCode, startTime, endTime));
    }
}
