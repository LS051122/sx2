package com.agri.common;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ReasonInput(@NotBlank @Size(max = 500) String reason) {}
