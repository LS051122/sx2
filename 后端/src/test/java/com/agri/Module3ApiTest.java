package com.agri;

import com.agri.mapper.AgriStore;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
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

@SpringBootTest(properties = {"app.auth.admin-password=Module3-Test-Only9", "app.auth.admin-username=admin"})
@AutoConfigureMockMvc
@ActiveProfiles("local")
class Module3ApiTest {
    private static final String PASSWORD = "Module3-Test-Only9";
    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper json;
    @Autowired private AgriStore db;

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
        call(post("/api/traces"), farmer, blockedDevice, 409);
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

        db.write("CREATE TABLE device (id BIGINT PRIMARY KEY, plot_id BIGINT NOT NULL)", Map.of());
        try {
            long devicePlot = createPlot(admin, farmerId, "设备引用地块");
            db.write("INSERT INTO device(id,plot_id) VALUES(10,:plot),(11,:other)",
                    args("plot", plot, "other", devicePlot));
            call(delete("/api/plots/{id}", devicePlot), admin, null, 409);
            trace.put("deviceIds", List.of(11));
            call(post("/api/traces"), farmer, trace, 400);
            trace.put("deviceIds", List.of(10));
            long linked = call(post("/api/traces"), farmer, trace, 200).asLong();
            call(post("/api/traces/{id}/publish", linked), admin, null, 200);
            assertEquals(10, call(get("/api/traces/{id}", linked), admin, null, 200).path("deviceIds").get(0).asInt());
        } finally {
            db.write("DROP TABLE device", Map.of());
        }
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
