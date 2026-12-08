package com.agri;

import com.agri.mapper.AgriStore;
import com.agri.service.ControlService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.io.ByteArrayInputStream;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static com.agri.mapper.AgriStore.args;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

@SpringBootTest(properties = {"app.auth.admin-password=Module3-Test-Only9", "app.auth.admin-username=admin",
        "app.iot.gateway-token=test-gateway-token"})
@AutoConfigureMockMvc
@ActiveProfiles("local")
class Module3ApiTest {
    private static final String PASSWORD = "Module3-Test-Only9";
    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper json;
    @Autowired private AgriStore db;
    @Autowired private ControlService controls;

    @Test
    void acceptsOneCaptchaAndRevokesAllSessionsAfterChangingPassword() throws Exception {
        JsonNode captcha = call(get("/api/auth/captcha"), null, null, 200);
        assertTrue(captcha.path("imageBase64").asText().startsWith("iVBOR"));
        assertEquals(120, captcha.path("expiresIn").asInt());
        String admin = login("admin", PASSWORD);
        createUser(admin, "pwfarmer", 3, List.of());
        String captchaId = fixedCaptcha(120);
        Map<String, Object> credentials = args("username", "pwfarmer", "password", PASSWORD,
                "captchaId", captchaId, "captchaCode", "0123");
        String first = call(post("/api/auth/login"), null, credentials, 200).path("token").asText();
        call(post("/api/auth/login"), null, credentials, 401);
        credentials.put("captchaId", fixedCaptcha(-1));
        call(post("/api/auth/login"), null, credentials, 401);
        String second = login("pwfarmer", PASSWORD);
        call(put("/api/auth/password"), first, args("oldPassword", PASSWORD, "newPassword", "Updated-Only9"), 200);
        call(get("/api/auth/me"), first, null, 401);
        call(get("/api/auth/me"), second, null, 401);
        String fresh = login("pwfarmer", "Updated-Only9");
        assertEquals("FARMER", call(get("/api/auth/me"), fresh, null, 200).path("role").asText());
        call(post("/api/auth/logout"), fresh, null, 200);
        call(get("/api/auth/me"), fresh, null, 401);
    }

    @Test
    void managesRolesAccountsAndPermissionChanges() throws Exception {
        call(get("/api/users"), null, null, 401);
        String admin = login("admin", PASSWORD);
        assertTrue(call(get("/api/permissions"), admin, null, 200).size() > 0);
        long id = call(post("/api/roles"), admin,
                args("name", "QA 巡检", "code", "OPS", "permissionCodes", List.of("plot:read")), 200).asLong();
        long userId = createUser(admin, "qaoperator", id, List.of());
        String operator = login("qaoperator", PASSWORD);
        call(get("/api/plots"), operator, null, 200);
        call(get("/api/farm-tasks"), operator, null, 403);
        call(get("/api/users"), operator, null, 403);
        call(put("/api/roles/{id}", id), admin,
                args("name", "QA 巡检", "code", "OPS", "permissionCodes", List.of("task:read")), 200);
        call(get("/api/plots"), operator, null, 403);
        call(get("/api/farm-tasks"), operator, null, 200);
        call(delete("/api/roles/{id}", id), admin, null, 409);
        JsonNode user = call(get("/api/users/{id}", userId), admin, null, 200);
        assertTrue(user.path("enabled").isBoolean());
        assertFalse(user.has("passwordHash"));
        call(delete("/api/users/{id}", userId), admin, null, 200);
        call(get("/api/auth/me"), operator, null, 401);
        call(delete("/api/roles/{id}", id), admin, null, 200);
        assertTrue(call(get("/api/audit-logs").param("keyword", "role"), admin, null, 200).path("total").asLong() >= 3);
    }

    @Test
    void enforcesPlotScopeAndWorkOrderTransitions() throws Exception {
        String admin = login("admin", PASSWORD);
        long farmerId = createUser(admin, "workfarmer", 3, List.of());
        createUser(admin, "otherfarmer", 3, List.of());
        long plot = createPlot(admin, farmerId, "工单验证地块");
        String farmer = login("workfarmer", PASSWORD);
        String other = login("otherfarmer", PASSWORD);
        assertEquals(1, call(get("/api/plots").param("keyword", "工单验证"), farmer, null, 200).path("total").asInt());
        assertEquals(0, call(get("/api/plots"), other, null, 200).path("total").asInt());
        call(get("/api/plots/{id}", plot), other, null, 403);
        call(get("/api/plots").param("pageSize", "101"), admin, null, 400);
        call(get("/api/plots").param("pageNum", "none"), admin, null, 400);
        long task = createTask(admin, plot);
        call(post("/api/farm-tasks/{id}/assign", task), admin, args("assigneeId", farmerId), 200);
        call(post("/api/farm-tasks/{id}/start", task), other, null, 403);
        call(post("/api/farm-tasks/{id}/complete", task), farmer, args("workHours", 1, "result", "完成"), 409);
        call(post("/api/farm-tasks/{id}/start", task), farmer, null, 200);
        String start = call(get("/api/farm-tasks/{id}", task), farmer, null, 200).path("actualStart").asText();
        assertTrue(start.endsWith("+08:00"));
        call(post("/api/farm-tasks/{id}/start", task), farmer, null, 200);
        assertEquals(start, call(get("/api/farm-tasks/{id}", task), farmer, null, 200).path("actualStart").asText());
        Map<String, Object> completion = args("workHours", 1.5, "result", "完成");
        call(post("/api/farm-tasks/{id}/complete", task), farmer, completion, 400);
        allowReportedTime(task);
        String recordedStart = call(get("/api/farm-tasks/{id}", task), farmer, null, 200).path("actualStart").asText();
        call(post("/api/farm-tasks/{id}/complete", task), farmer, completion, 200);
        call(post("/api/farm-tasks/{id}/complete", task), farmer, completion, 200);
        call(post("/api/farm-tasks/{id}/complete", task), farmer, args("workHours", 2, "result", "完成"), 409);
        JsonNode closed = call(get("/api/farm-tasks/{id}", task), admin, null, 200);
        assertEquals("COMPLETED", closed.path("status").asText());
        assertEquals(recordedStart, closed.path("actualStart").asText());
        call(delete("/api/plots/{id}", plot), admin, null, 409);
        long vacant = createPlot(admin, farmerId, "可删除地块");
        call(delete("/api/plots/{id}", vacant), admin, null, 200);
        call(get("/api/plots/{id}", vacant), admin, null, 404);
        long cancelled = createTask(admin, plot);
        var cancellation = args("reason", "天气变化");
        call(post("/api/farm-tasks/{id}/cancel", cancelled), admin, cancellation, 200);
        call(post("/api/farm-tasks/{id}/cancel", cancelled), admin, cancellation, 200);
        call(post("/api/farm-tasks/{id}/cancel", cancelled), admin, args("reason", "另一个原因"), 409);
    }

    @Test
    void keepsInventoryAndTraceHistoryConsistent() throws Exception {
        String admin = login("admin", PASSWORD);
        long farmerId = createUser(admin, "storefarmer", 3, List.of());
        long plot = createPlot(admin, farmerId, "生产验证地块");
        String farmer = login("storefarmer", PASSWORD);
        long material = call(post("/api/materials"), admin,
                args("name", "农资验收", "unit", "kg", "warningStock", 2), 200).asLong();
        var movement = args("materialId", material, "plotId", plot, "direction", "IN",
                "quantity", 10, "reason", "验收入库", "requestId", UUID.randomUUID().toString());
        call(post("/api/material-movements"), farmer, movement, 403);
        call(post("/api/material-movements"), admin, movement, 200);
        movement.put("direction", "OUT");
        movement.put("requestId", UUID.randomUUID().toString());
        movement.put("quantity", 3);
        long withdrawn = call(post("/api/material-movements"), farmer, movement, 200).asLong();
        assertEquals(withdrawn, call(post("/api/material-movements"), farmer, movement, 200).asLong());
        movement.put("quantity", 4);
        call(post("/api/material-movements"), farmer, movement, 409);
        movement.put("requestId", UUID.randomUUID().toString());
        movement.put("quantity", 8);
        call(post("/api/material-movements"), farmer, movement, 409);
        assertEquals(7, call(get("/api/materials/{id}", material), admin, null, 200).path("stock").asInt());

        long task = createTask(admin, plot);
        call(post("/api/farm-tasks/{id}/assign", task), admin, args("assigneeId", farmerId), 200);
        call(post("/api/farm-tasks/{id}/start", task), farmer, null, 200);
        allowReportedTime(task);
        call(post("/api/farm-tasks/{id}/complete", task), farmer, args("workHours", 1, "result", "内部信息"), 200);
        var batch = args("batchNo", "qa-harvest", "plotId", plot, "productName", "验收产品",
                "harvestDate", "2026-12-02", "yieldKg", 12.25);
        long harvest = call(post("/api/harvests"), farmer, batch, 200).asLong();
        var trace = args("harvestId", harvest, "taskIds", List.of(task), "deviceIds", List.of(),
                "testReportUrl", "https://example.org/report.pdf", "description", "内部说明");
        var blockedDevice = args("harvestId", harvest, "taskIds", List.of(task), "deviceIds", List.of(99999),
                "testReportUrl", "https://example.org/report.pdf", "description", "内部说明");
        call(post("/api/traces"), farmer, blockedDevice, 400);
        long id = call(post("/api/traces"), farmer, trace, 200).asLong();
        String code = call(get("/api/traces/{id}", id), farmer, null, 200).path("traceCode").asText();
        call(get("/api/public/traces/{code}", code), null, null, 404);
        call(post("/api/traces/{id}/publish", id), farmer, null, 403);
        call(post("/api/traces/{id}/publish", id), admin, null, 200);
        batch.put("productName", "调整后的名称");
        call(put("/api/harvests/{id}", harvest), farmer, batch, 200);
        var published = call(get("/api/public/traces/{code}", code), null, null, 200);
        assertEquals("验收产品", published.path("productName").asText());
        assertEquals("灌溉记录", published.path("farmRecords").get(0).asText());
        assertFalse(published.has("taskIds"));
        assertFalse(published.has("deviceIds"));
        call(post("/api/traces/{id}/revoke", id), admin, args("reason", "验收撤下"), 200);
        call(get("/api/public/traces/{code}", code), null, null, 404);

        long devicePlot = createPlot(admin, farmerId, "设备引用地块");
        long local = call(post("/api/devices"), admin, args("code", "TRACE-1", "name", "溯源传感器",
                "plotId", plot, "type", "SENSOR", "metricCodes", List.of("AIR_TEMP")), 200).asLong();
        long otherDevice = call(post("/api/devices"), admin, args("code", "TRACE-2", "name", "其他地块设备",
                "plotId", devicePlot, "type", "PUMP", "metricCodes", List.of()), 200).asLong();
        call(delete("/api/plots/{id}", devicePlot), admin, null, 409);
        trace.put("deviceIds", List.of(otherDevice));
        call(post("/api/traces"), farmer, trace, 400);
        trace.put("deviceIds", List.of(local));
        long linked = call(post("/api/traces"), farmer, trace, 200).asLong();
        call(post("/api/traces/{id}/publish", linked), admin, null, 200);
        assertEquals(local, call(get("/api/traces/{id}", linked), admin, null, 200).path("deviceIds").get(0).asLong());
    }

    @Test
    void ingestsTimeSeriesDeduplicatesAlertsAndExportsOnlyValidSamples() throws Exception {
        String admin = login("admin", PASSWORD);
        long keeper = createUser(admin, "sensorfarmer", 3, List.of());
        long plot = createPlot(admin, keeper, "监测验收地块");
        long id = call(post("/api/devices"), admin, args("code", "QA-SENSOR", "name", "温湿度传感器",
                "plotId", plot, "type", "SENSOR", "metricCodes", List.of("AIR_TEMP", "AIR_HUMIDITY")), 200).asLong();
        call(post("/api/alert-thresholds"), admin, args("plotId", plot, "metricCode", "AIR_TEMP",
                "upperLimit", 20, "lowerLimit", null, "enabled", true), 200);
        var now = AgriStore.now().atOffset(AgriStore.CHINA);
        var start = now.minusSeconds(100);
        var first = args("metricCode", "AIR_TEMP", "value", 22, "valid", true, "collectedAt", start.toString());
        var next = args("metricCode", "AIR_TEMP", "value", 24, "valid", true, "collectedAt", now.minusSeconds(90).toString());
        var bad = args("metricCode", "AIR_TEMP", "value", 300, "valid", true, "collectedAt", now.minusSeconds(80).toString());
        var edge = args("metricCode", "AIR_TEMP", "value", 27, "valid", true, "collectedAt", now.minusSeconds(75).toString());
        var readings = args("runStatus", "UNKNOWN", "readings", List.of(first, next, bad, edge));
        call(post("/api/gateway/devices/QA-SENSOR/telemetry"), null, readings, 401);
        call(gateway("/api/gateway/devices/QA-SENSOR/telemetry"), null, readings, 200);
        call(gateway("/api/gateway/devices/QA-SENSOR/telemetry"), null, readings, 200);
        assertEquals(27, call(get("/api/devices/{id}/metrics/latest", id), admin, null, 200).get(0).path("value").asInt());
        var history = call(get("/api/devices/{id}/metrics/history", id).param("metricCode", "AIR_TEMP")
                .param("startTime", start.toString()).param("endTime", now.minusSeconds(75).toString()), admin, null, 200);
        assertEquals(3, history.path("total").asInt());
        assertEquals(22, history.path("records").get(0).path("value").asInt());
        assertTrue(history.path("records").get(2).path("value").isNull());
        call(get("/api/devices/{id}/metrics/history", id).param("metricCode", "AIR_TEMP")
                .param("startTime", now.minusDays(40).toString()).param("endTime", now.toString()), admin, null, 400);

        var reportQuery = get("/api/reports/environment").param("plotId", Long.toString(plot))
                .param("startTime", start.toString()).param("endTime", now.minusSeconds(75).toString());
        var report = call(reportQuery, admin, null, 200).path("records");
        assertEquals(2, report.size());
        assertEquals(0, report.get(0).path("count").asInt());
        assertTrue(report.get(0).path("avg").isNull());
        assertEquals(2, report.get(1).path("count").asInt());
        assertEquals(23, report.get(1).path("avg").asInt());
        var trends = call(get("/api/dashboard/trends").param("plotId", Long.toString(plot)).param("metricCode", "AIR_TEMP")
                .param("startTime", start.toString()).param("endTime", now.minusSeconds(75).toString()), admin, null, 200);
        assertTrue(trends.size() > 0);
        assertTrue(trends.findValues("value").stream().anyMatch(point -> point.asDouble() >= 22));
        var file = mvc.perform(get("/api/reports/environment/export").header("Authorization", "Bearer " + admin)
                .param("plotId", Long.toString(plot)).param("startTime", start.toString())
                .param("endTime", now.minusSeconds(75).toString())).andReturn().getResponse();
        assertEquals(200, file.getStatus());
        assertEquals("attachment; filename=environment.xlsx", file.getHeader("Content-Disposition"));
        try (var workbook = new XSSFWorkbook(new ByteArrayInputStream(file.getContentAsByteArray()))) {
            assertEquals(23, workbook.getSheetAt(0).getRow(2).getCell(7).getNumericCellValue());
        }
        String stranger = login("sensorfarmer", PASSWORD);
        assertEquals(1, call(get("/api/dashboard/summary"), stranger, null, 200).path("onlineDevices").asInt());
        call(get("/api/screen/summary"), stranger, null, 403);
        long regulator = createUser(admin, "sensorviewer", 4, List.of());
        assertTrue(regulator > 0);
        String viewer = login("sensorviewer", PASSWORD);
        call(get("/api/devices/{id}", id), viewer, null, 403);
        assertEquals(0, call(get("/api/screen/summary"), viewer, null, 200).path("onlineDevices").asInt());

        var alerts = call(get("/api/alerts").param("plotId", Long.toString(plot)), admin, null, 200).path("records");
        long event = alerts.findValues("type").stream().filter(type -> "ENV_LIMIT".equals(type.asText())).count();
        assertEquals(1, event);
        long alertId = 0;
        for (var alert : alerts) {
            if ("ENV_LIMIT".equals(alert.path("type").asText())) alertId = alert.path("id").asLong();
        }
        assertTrue(alertId > 0);
        call(post("/api/alerts/{id}/archive", alertId), admin, null, 409);
        call(post("/api/alerts/{id}/acknowledge", alertId), admin, null, 200);
        call(post("/api/alerts/{id}/resolve", alertId), admin, args("reason", "检查通风"), 200);
        call(post("/api/alerts/{id}/archive", alertId), admin, null, 200);
        var persistent = args("metricCode", "AIR_TEMP", "value", 26, "valid", true, "collectedAt", now.minusSeconds(70));
        call(gateway("/api/gateway/devices/QA-SENSOR/telemetry"), null,
                args("runStatus", "UNKNOWN", "readings", List.of(persistent)), 200);
        assertEquals(2, call(get("/api/alerts").param("plotId", Long.toString(plot)), admin, null, 200).path("total").asInt());
        var recovery = args("metricCode", "AIR_TEMP", "value", 19, "valid", true, "collectedAt", now.minusSeconds(65));
        var recurrence = args("metricCode", "AIR_TEMP", "value", 26, "valid", true, "collectedAt", now.minusSeconds(60));
        call(gateway("/api/gateway/devices/QA-SENSOR/telemetry"), null,
                args("runStatus", "UNKNOWN", "readings", List.of(recovery, recurrence)), 200);
        assertEquals(3, call(get("/api/alerts").param("plotId", Long.toString(plot)), admin, null, 200).path("total").asInt());
        assertEquals(3, db.count("SELECT COUNT(*) FROM alert_action WHERE alert_id=:id", args("id", alertId)));
        call(delete("/api/devices/{id}", id), admin, null, 409);
    }

    @Test
    void handlesCommandReceiptsSafetyInterlocksBatchRetriesAndTimeouts() throws Exception {
        String admin = login("admin", PASSWORD);
        long keeper = createUser(admin, "controlfarmer", 3, List.of());
        long plot = createPlot(admin, keeper, "远控验收地块");
        long id = call(post("/api/devices"), admin, args("code", "QA-PUMP", "name", "灌溉水泵",
                "plotId", plot, "type", "PUMP", "metricCodes", List.of()), 200).asLong();
        long unconnected = call(post("/api/devices"), admin, args("code", "QA-OFFLINE", "name", "离线水泵",
                "plotId", plot, "type", "PUMP", "metricCodes", List.of()), 200).asLong();
        var request = args("requestId", UUID.randomUUID(), "action", "START");
        call(post("/api/devices/{id}/control", id), admin, request, 409);
        var heartbeat = args("runStatus", "STOPPED", "readings", List.of());
        call(gateway("/api/gateway/devices/QA-PUMP/telemetry"), null, heartbeat, 200);
        call(put("/api/devices/{id}/lock", id), admin, args("locked", true, "reason", "检修"), 200);
        call(post("/api/devices/{id}/control", id), admin, request, 409);
        call(put("/api/devices/{id}/lock", id), admin, args("locked", false, "reason", "检修完成"), 200);
        var pending = call(post("/api/devices/{id}/control", id), admin, request, 200);
        long command = pending.path("id").asLong();
        assertEquals("PENDING", pending.path("status").asText());
        assertEquals(command, call(post("/api/devices/{id}/control", id), admin, request, 200).path("id").asLong());
        call(post("/api/devices/{id}/control", id), admin, args("requestId", request.get("requestId"), "action", "STOP"), 409);
        assertEquals(command, call(gateway("/api/gateway/devices/QA-PUMP/commands/claim"), null, null, 200).get(0).path("id").asLong());
        assertEquals(0, call(gateway("/api/gateway/devices/QA-PUMP/commands/claim"), null, null, 200).size());
        call(gateway("/api/gateway/devices/QA-PUMP/commands/" + command + "/receipt"), null, args("success", true), 200);
        assertEquals("SUCCESS", call(get("/api/control-commands/{id}", command), admin, null, 200).path("status").asText());
        assertEquals("RUNNING", call(get("/api/devices/{id}", id), admin, null, 200).path("runStatus").asText());
        var batchInput = args("deviceIds", List.of(id, unconnected), "action", "STOP", "requestId", UUID.randomUUID());
        var batch = call(post("/api/device-controls/batch"), admin, batchInput, 200);
        long stop = batch.path("results").get(0).path("commandId").asLong();
        assertTrue(batch.path("results").get(0).path("accepted").asBoolean());
        assertFalse(batch.path("results").get(1).path("accepted").asBoolean());
        assertEquals(batch, call(post("/api/device-controls/batch"), admin, batchInput, 200));
        call(gateway("/api/gateway/devices/QA-PUMP/commands/claim"), null, null, 200);
        call(gateway("/api/gateway/devices/QA-PUMP/commands/" + stop + "/receipt"), null,
                args("success", false, "reason", "设备拒绝停止"), 200);
        assertEquals("FAILED", call(get("/api/control-commands/{id}", stop), admin, null, 200).path("status").asText());
        long overdue = call(post("/api/devices/{id}/control", id), admin,
                args("requestId", UUID.randomUUID(), "action", "STOP"), 200).path("id").asLong();
        db.write("UPDATE control_command SET created_at=:before WHERE id=:id", args("id", overdue, "before", AgriStore.now().minusSeconds(31)));
        controls.expire();
        assertEquals("TIMEOUT", call(get("/api/control-commands/{id}", overdue), admin, null, 200).path("status").asText());
        call(gateway("/api/gateway/devices/QA-PUMP/commands/" + overdue + "/receipt"), null, args("success", true), 409);
        assertEquals(3, call(get("/api/control-commands").param("deviceId", Long.toString(id)), admin, null, 200).path("total").asInt());
    }

    private static MockHttpServletRequestBuilder gateway(String path) {
        return post(path).header("X-Gateway-Token", "test-gateway-token");
    }

    private String login(String username, String password) throws Exception {
        return call(post("/api/auth/login"), null,
                args("username", username, "password", password, "captchaId", fixedCaptcha(120), "captchaCode", "0123"),
                200).path("token").asText();
    }

    private String fixedCaptcha(long ttl) {
        String id = UUID.randomUUID().toString();
        db.write("INSERT INTO agri_captcha(id,answer,expires_at) VALUES(:id,'0123',:expiry)",
                args("id", id, "expiry", Instant.now().getEpochSecond() + ttl));
        return id;
    }

    private long createUser(String admin, String username, long role, List<Long> plots) throws Exception {
        return call(post("/api/users"), admin, args("username", username, "realName", "验收用户", "roleId", role,
                "plotIds", plots, "enabled", true, "initialPassword", PASSWORD), 200).asLong();
    }

    private long createPlot(String admin, long farmer, String name) throws Exception {
        return call(post("/api/plots"), admin, args("name", name, "cropType", "茶叶", "area", 2.5,
                "location", "农业园区", "farmerId", farmer), 200).asLong();
    }

    private long createTask(String admin, long plot) throws Exception {
        return call(post("/api/farm-tasks"), admin, args("title", "灌溉工单", "plotId", plot, "type", "IRRIGATION",
                "plannedStart", "2026-12-02T08:00:00+08:00", "plannedEnd", "2026-12-02T10:00:00+08:00",
                "description", "灌溉测试"), 200).asLong();
    }

    private void allowReportedTime(long task) {
        db.write("UPDATE agri_task SET actual_start=:start WHERE id=:id",
                args("start", AgriStore.now().minusHours(2), "id", task));
    }

    private JsonNode call(MockHttpServletRequestBuilder request, String token, Object body, int expected) throws Exception {
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        if (body != null) {
            request.contentType("application/json").content(json.writeValueAsBytes(body));
        }
        var response = mvc.perform(request).andReturn().getResponse();
        String content = response.getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        assertEquals(expected, response.getStatus(), content);
        var document = json.readTree(content);
        assertEquals(expected, document.path("code").asInt(), content);
        assertTrue(document.has("message"));
        assertTrue(document.has("data"));
        return document.path("data");
    }
}
