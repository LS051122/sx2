package com.agri.common;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Positive;
import jakarta.validation.ReportAsSingleViolation;
import java.lang.annotation.Retention;
import java.lang.annotation.Target;

import static java.lang.annotation.ElementType.*;
import static java.lang.annotation.RetentionPolicy.RUNTIME;

@Target({FIELD, METHOD, PARAMETER, TYPE_USE, ANNOTATION_TYPE})
@Retention(RUNTIME)
@Constraint(validatedBy = {})
@Positive
@Max(9007199254740991L)
@ReportAsSingleViolation
public @interface SafeId {
    String message() default "必须为正整数且在 JavaScript 安全整数范围内";
    Class<?>[] groups() default {};
    Class<? extends Payload>[] payload() default {};
}
