package com.agri.iot;

import com.agri.common.Result;
import com.agri.common.SafeId;
import com.agri.system.Access;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.*;

import static com.agri.data.Values.RoleCode.ADMIN;
import static com.agri.iot.IotDtos.*;

@Profile("module3-demo")
@RestController
@RequestMapping("/api/_demo/gateway")
@RequiredArgsConstructor
public class DemoGatewayController {
    private final GatewayService gateway;
    private final ControlService controls;
    private final Access access;

    @PostMapping("/devices/{id}/heartbeat")
    Result<Void> heartbeat(@PathVariable @SafeId long id, @Valid @RequestBody Heartbeat input) {
        gateway.heartbeat(id, input);
        return Result.ok();
    }

    @PostMapping("/devices/{id}/metrics")
    Result<Void> sample(@PathVariable @SafeId long id, @Valid @RequestBody Sample input) {
        gateway.sample(id, input);
        return Result.ok();
    }

    @PostMapping("/commands/{id}/receipt")
    Result<Void> receipt(@PathVariable @SafeId long id, @Valid @RequestBody Receipt input) {
        access.require("device:write", ADMIN);
        controls.receipt(id, input);
        return Result.ok();
    }
}
