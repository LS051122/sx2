package com.agri.farm;

import com.agri.common.Paging;
import com.agri.common.Paging.PageResult;
import com.agri.common.ReasonInput;
import com.agri.common.Result;
import com.agri.common.SafeId;
import com.agri.data.Values.TaskStatus;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import static com.agri.farm.FarmDtos.*;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class FarmController {
    private final PlotService plots;
    private final TaskService tasks;

    @GetMapping("/plots")
    Result<PageResult<PlotView>> plots(@Valid @ModelAttribute Paging paging,
                                      @RequestParam(required = false) @SafeId Long plotId) {
        return Result.ok(plots.page(paging, plotId));
    }

    @PostMapping("/plots")
    Result<Long> createPlot(@Valid @RequestBody PlotInput input) {
        return Result.ok(plots.create(input));
    }

    @GetMapping("/plots/{id}")
    Result<PlotView> plot(@PathVariable @SafeId long id) {
        return Result.ok(plots.detail(id));
    }

    @PutMapping("/plots/{id}")
    Result<Void> updatePlot(@PathVariable @SafeId long id, @Valid @RequestBody PlotInput input) {
        plots.update(id, input);
        return Result.ok();
    }

    @DeleteMapping("/plots/{id}")
    Result<Void> deletePlot(@PathVariable @SafeId long id) {
        plots.delete(id);
        return Result.ok();
    }

    @GetMapping("/farm-tasks")
    Result<PageResult<TaskView>> tasks(@Valid @ModelAttribute Paging paging,
                                      @RequestParam(required = false) @SafeId Long plotId,
                                      @RequestParam(required = false) TaskStatus status) {
        return Result.ok(tasks.page(paging, plotId, status));
    }

    @PostMapping("/farm-tasks")
    Result<Long> createTask(@Valid @RequestBody TaskInput input) {
        return Result.ok(tasks.create(input));
    }

    @GetMapping("/farm-tasks/{id}")
    Result<TaskView> task(@PathVariable @SafeId long id) {
        return Result.ok(tasks.detail(id));
    }

    @PutMapping("/farm-tasks/{id}")
    Result<Void> updateTask(@PathVariable @SafeId long id, @Valid @RequestBody TaskInput input) {
        tasks.update(id, input);
        return Result.ok();
    }

    @PostMapping("/farm-tasks/{id}/assign")
    Result<Void> assignTask(@PathVariable @SafeId long id, @Valid @RequestBody AssignInput input) {
        tasks.assign(id, input);
        return Result.ok();
    }

    @PostMapping("/farm-tasks/{id}/start")
    Result<Void> startTask(@PathVariable @SafeId long id) {
        tasks.start(id);
        return Result.ok();
    }

    @PostMapping("/farm-tasks/{id}/complete")
    Result<Void> completeTask(@PathVariable @SafeId long id, @Valid @RequestBody CompleteInput input) {
        tasks.complete(id, input);
        return Result.ok();
    }

    @PostMapping("/farm-tasks/{id}/cancel")
    Result<Void> cancelTask(@PathVariable @SafeId long id, @Valid @RequestBody ReasonInput input) {
        tasks.cancel(id, input);
        return Result.ok();
    }
}
