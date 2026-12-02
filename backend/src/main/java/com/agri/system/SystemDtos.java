package com.agri.system;

import com.agri.common.SafeId;
import com.agri.data.Values.RoleCode;
import com.agri.data.Values.PermissionType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.OffsetDateTime;
import java.util.List;

public final class SystemDtos {
    private SystemDtos() {}

    public interface UserFields {
        String username();
        String realName();
        Long roleId();
        List<Long> plotIds();
        Boolean enabled();
    }

    public record CreateUser(
            @NotNull @Pattern(regexp = "^[A-Za-z][A-Za-z0-9_]{3,31}$") String username,
            @NotBlank @Size(max = 50) String realName, @NotNull @SafeId Long roleId,
            @NotNull List<@NotNull @SafeId Long> plotIds, @NotNull Boolean enabled,
            @NotNull @Size(min = 8, max = 64) String initialPassword) implements UserFields {}

    public record UpdateUser(
            @NotNull @Pattern(regexp = "^[A-Za-z][A-Za-z0-9_]{3,31}$") String username,
            @NotBlank @Size(max = 50) String realName, @NotNull @SafeId Long roleId,
            @NotNull List<@NotNull @SafeId Long> plotIds, @NotNull Boolean enabled) implements UserFields {}

    public record RoleInput(@NotBlank @Size(max = 30) String name, @NotNull RoleCode code,
                            @NotNull List<@NotBlank @Size(max = 80) String> permissionCodes) {}

    public record UserView(long id, String username, String realName, long roleId, List<Long> plotIds,
                           boolean enabled, OffsetDateTime createdAt) {}

    public record RoleView(long id, String name, RoleCode code, List<String> permissionCodes) {}

    public record PermissionView(String code, String name, PermissionType type, String parentCode) {}
}
