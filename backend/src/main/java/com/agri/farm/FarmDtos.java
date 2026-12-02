package com.agri.farm;

import com.agri.common.SafeId;
import com.agri.data.Values.PlotStatus;
import com.agri.data.Values.TaskStatus;
import com.agri.data.Values.TaskType;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.OffsetDateTime;

public final class FarmDtos {
    private FarmDtos() {}

    public record PlotInput(@NotBlank @Size(max = 50) String name, @NotBlank @Size(max = 50) String cropType,
                            @NotNull @DecimalMin(value = "0", inclusive = false) @Digits(integer = 12, fraction = 2) BigDecimal area,
                            @NotBlank @Size(max = 200) String location,
                            @DecimalMin("-180") @DecimalMax("180") @Digits(integer = 3, fraction = 15) BigDecimal longitude,
                            @DecimalMin("-90") @DecimalMax("90") @Digits(integer = 3, fraction = 15) BigDecimal latitude,
                            @NotNull @SafeId Long farmerId) {}

    public record PlotView(long id, String name, String cropType, BigDecimal area, String location,
                           BigDecimal longitude, BigDecimal latitude, long farmerId, PlotStatus status,
                           OffsetDateTime createdAt, OffsetDateTime updatedAt) {}

    public record TaskInput(@NotBlank @Size(max = 100) String title, @NotNull @SafeId Long plotId,
                            @NotNull TaskType type, @NotNull OffsetDateTime plannedStart,
                            @NotNull OffsetDateTime plannedEnd, @NotBlank @Size(max = 1000) String description) {}

    public record TaskView(long id, String title, long plotId, TaskType type, OffsetDateTime plannedStart,
                           OffsetDateTime plannedEnd, String description, TaskStatus status, Long assigneeId,
                           OffsetDateTime actualStart, OffsetDateTime actualEnd, BigDecimal workHours, String result) {}

    public record AssignInput(@NotNull @SafeId Long assigneeId) {}

    public record CompleteInput(@NotNull @DecimalMin(value = "0", inclusive = false) @DecimalMax("24")
                                @Digits(integer = 2, fraction = 1) BigDecimal workHours,
                                @NotBlank @Size(max = 1000) String result) {}

}
