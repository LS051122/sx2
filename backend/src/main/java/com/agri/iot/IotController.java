package com.agri.iot;

import com.agri.common.Paging;
import com.agri.common.Paging.PageResult;
import com.agri.common.ReasonInput;
import com.agri.common.Result;
import com.agri.common.SafeId;
import com.agri.data.Values.*;
import jakarta.validation.Valid;
import java.time.OffsetDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

import static com.agri.iot.IotDtos.*;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class IotController {
    private final DeviceService devices;
    private final ControlService controls;
    private final AlertService alerts;

    @GetMapping("/devices")
    Result<PageResult<DeviceView>> devices(@Valid @ModelAttribute Paging paging,
                                           @RequestParam(required = false) @SafeId Long plotId,
                                           @RequestParam(required = false) OnlineStatus status,
                                           @RequestParam(required = false) DeviceType type) {
        return Result.ok(devices.page(paging, plotId, status, type));
    }

    @PostMapping("/devices")
    Result<Long> createDevice(@Valid @RequestBody DeviceInput input) {
        return Result.ok(devices.create(input));
    }

    @GetMapping("/devices/{id}")
    Result<DeviceView> device(@PathVariable @SafeId long id) {
        return Result.ok(devices.detail(id));
    }

    @PutMapping("/devices/{id}")
    Result<Void> updateDevice(@PathVariable @SafeId long id, @Valid @RequestBody DeviceInput input) {
        devices.update(id, input);
        return Result.ok();
    }

    @DeleteMapping("/devices/{id}")
    Result<Void> deleteDevice(@PathVariable @SafeId long id) {
        devices.delete(id);
        return Result.ok();
    }

    @GetMapping("/devices/{id}/metrics/latest")
    Result<List<MetricView>> latest(@PathVariable @SafeId long id) {
        return Result.ok(devices.latest(id));
    }

    @GetMapping("/devices/{id}/metrics/history")
    Result<PageResult<MetricView>> history(@PathVariable @SafeId long id, @Valid @ModelAttribute Paging paging,
                    @RequestParam MetricCode metricCode,
                    @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime startTime,
                    @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime endTime) {
        return Result.ok(devices.history(id, paging, metricCode, startTime, endTime));
    }

    @PostMapping("/devices/{id}/control")
    Result<CommandView> control(@PathVariable @SafeId long id, @Valid @RequestBody ControlInput input) {
        return Result.ok(controls.submit(id, input));
    }

    @PutMapping("/devices/{id}/lock")
    Result<Void> lock(@PathVariable @SafeId long id, @Valid @RequestBody LockInput input) {
        controls.lock(id, input);
        return Result.ok();
    }

    @GetMapping("/control-commands")
    Result<PageResult<CommandView>> commands(@Valid @ModelAttribute Paging paging,
                                            @RequestParam(required = false) @SafeId Long deviceId) {
        return Result.ok(controls.page(paging, deviceId));
    }

    @GetMapping("/control-commands/{id}")
    Result<CommandView> command(@PathVariable @SafeId long id) {
        return Result.ok(controls.detail(id));
    }

    @GetMapping("/alerts")
    Result<PageResult<AlertView>> alerts(@Valid @ModelAttribute Paging paging,
                                        @RequestParam(required = false) @SafeId Long plotId,
                                        @RequestParam(required = false) AlertStatus status,
                                        @RequestParam(required = false) AlertLevel level) {
        return Result.ok(alerts.page(paging, plotId, status, level));
    }

    @GetMapping("/alerts/{id}")
    Result<AlertView> alert(@PathVariable @SafeId long id) {
        return Result.ok(alerts.detail(id));
    }

    @PostMapping("/alerts/{id}/acknowledge")
    Result<Void> acknowledge(@PathVariable @SafeId long id) {
        alerts.transition(id, AlertService.Transition.ACKNOWLEDGE, null);
        return Result.ok();
    }

    @PostMapping("/alerts/{id}/resolve")
    Result<Void> resolve(@PathVariable @SafeId long id, @Valid @RequestBody ReasonInput input) {
        alerts.transition(id, AlertService.Transition.RESOLVE, input.reason());
        return Result.ok();
    }

    @PostMapping("/alerts/{id}/archive")
    Result<Void> archive(@PathVariable @SafeId long id) {
        alerts.transition(id, AlertService.Transition.ARCHIVE, null);
        return Result.ok();
    }

    @GetMapping("/alert-thresholds")
    Result<PageResult<ThresholdView>> thresholds(@Valid @ModelAttribute Paging paging,
                                              @RequestParam(required = false) @SafeId Long plotId) {
        return Result.ok(alerts.thresholds(paging, plotId));
    }

    @PostMapping("/alert-thresholds")
    Result<Long> createThreshold(@Valid @RequestBody ThresholdInput input) {
        return Result.ok(alerts.saveThreshold(null, input));
    }

    @PutMapping("/alert-thresholds/{id}")
    Result<Void> updateThreshold(@PathVariable @SafeId long id, @Valid @RequestBody ThresholdInput input) {
        alerts.saveThreshold(id, input);
        return Result.ok();
    }
}
