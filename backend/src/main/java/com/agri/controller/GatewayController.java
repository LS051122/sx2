package com.agri.controller;

import com.agri.common.ApiException;
import com.agri.common.ApiResponse;
import com.agri.service.ControlService;
import com.agri.service.DeviceService;
import com.agri.service.IoTModels.Receipt;
import com.agri.service.IoTModels.Telemetry;
import jakarta.validation.Valid;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/gateway/devices/{code}")
public class GatewayController {
    private final DeviceService devices;
    private final ControlService controls;
    private final String token;

    public GatewayController(DeviceService devices, ControlService controls,
                             @Value("${app.iot.gateway-token}") String token) {
        this.devices = devices;
        this.controls = controls;
        this.token = token;
    }

    @PostMapping("/telemetry")
    public ApiResponse<Void> telemetry(@RequestHeader(name = "X-Gateway-Token", defaultValue = "") String provided,
                                       @PathVariable String code, @Valid @RequestBody Telemetry input) {
        authenticate(provided);
        devices.telemetry(code, input);
        return ApiResponse.success(null);
    }

    @PostMapping("/commands/claim")
    public ApiResponse<List<Map<String, Object>>> claim(
            @RequestHeader(name = "X-Gateway-Token", defaultValue = "") String provided, @PathVariable String code) {
        authenticate(provided);
        return ApiResponse.success(controls.claim(code));
    }

    @PostMapping("/commands/{id}/receipt")
    public ApiResponse<Void> receipt(@RequestHeader(name = "X-Gateway-Token", defaultValue = "") String provided,
                                     @PathVariable String code, @PathVariable long id, @Valid @RequestBody Receipt input) {
        authenticate(provided);
        controls.receipt(code, id, input);
        return ApiResponse.success(null);
    }

    private void authenticate(String provided) {
        if (token.isBlank() || !MessageDigest.isEqual(token.getBytes(StandardCharsets.UTF_8),
                provided.getBytes(StandardCharsets.UTF_8))) {
            throw ApiException.unauthorized();
        }
    }
}
