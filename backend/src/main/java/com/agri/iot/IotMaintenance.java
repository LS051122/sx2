package com.agri.iot;

import com.agri.common.BizException;
import com.agri.data.DeviceMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class IotMaintenance {
    private final DeviceMapper devices;
    private final DeviceService deviceService;
    private final ControlService controls;
    private final GatewayService gateway;

    @Scheduled(fixedDelay = 1000)
    void expireCommands() {
        controls.expirePending();
    }

    @Scheduled(fixedDelay = 15000)
    void detectOfflineDevices() {
        for (var id : devices.missingHeartbeats(deviceService.heartbeatCutoff())) {
            try {
                gateway.checkOffline(id);
            } catch (BizException error) {
                if (error.getCode() != 404) {
                    throw error;
                }
            }
        }
    }
}
