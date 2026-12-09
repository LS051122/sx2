package com.agri.mapper;

import com.agri.common.ApiException;
import com.agri.common.PageResult;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;

@Repository
public class AgriStore {
    public static final ZoneOffset CHINA = ZoneOffset.ofHours(8);
    private final NamedParameterJdbcTemplate db;

    public AgriStore(JdbcTemplate jdbc) {
        this.db = new NamedParameterJdbcTemplate(jdbc);
    }

    public static LocalDateTime now() {
        return LocalDateTime.now(CHINA).truncatedTo(ChronoUnit.MICROS);
    }

    public static Map<String, Object> args(Object... pairs) {
        Map<String, Object> result = new HashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            result.put((String) pairs[i], pairs[i + 1]);
        }
        return result;
    }

    public List<Map<String, Object>> rows(String sql, Map<String, ?> args) {
        return db.query(sql, args, (rs, index) -> row(rs));
    }

    public <T> List<T> values(String sql, Map<String, ?> args, Class<T> type) {
        return db.queryForList(sql, args, type);
    }

    public Map<String, Object> require(String sql, Map<String, ?> args, String message) {
        return optional(sql, args).orElseThrow(() -> ApiException.missing(message));
    }

    public Optional<Map<String, Object>> optional(String sql, Map<String, ?> args) {
        return rows(sql, args).stream().findFirst();
    }

    public long count(String sql, Map<String, ?> args) {
        return Objects.requireNonNull(db.queryForObject(sql, args, Long.class));
    }

    public int write(String sql, Map<String, ?> args) {
        return db.update(sql, args);
    }

    public long insert(String sql, Map<String, ?> args) {
        GeneratedKeyHolder key = new GeneratedKeyHolder();
        db.update(sql, new MapSqlParameterSource(args), key, new String[]{"id"});
        return Objects.requireNonNull(key.getKey()).longValue();
    }

    public PageResult<Map<String, Object>> page(String columns, String from, String order, Map<String, Object> args,
                                                PageResult.Request request) {
        long count = count("SELECT COUNT(*) " + from, args);
        List<Map<String, Object>> records = List.of();
        if (request.offset() < count) {
            args.put("limit", request.pageSize());
            args.put("offset", request.offset());
            records = rows("SELECT " + columns + " " + from + " ORDER BY " + order + " LIMIT :limit OFFSET :offset", args);
        }
        return new PageResult<>(records, count, request.pageNum(), request.pageSize());
    }

    public void lockWrites() {
        values("SELECT id FROM agri_guard WHERE id=1 FOR UPDATE", Map.of(), Long.class);
    }

    public void audit(long actor, String operation, String type, long id) {
        write("""
                INSERT INTO agri_audit(operator_id,operation,target_type,target_id,result,created_at)
                VALUES(:actor,:op,:type,:id,'SUCCESS',:now)
                """, args("actor", actor, "op", operation, "type", type, "id", id, "now", now()));
    }

    private static Map<String, Object> row(ResultSet rs) throws SQLException {
        Map<String, Object> row = new LinkedHashMap<>();
        ResultSetMetaData metadata = rs.getMetaData();
        for (int i = 1; i <= metadata.getColumnCount(); i++) {
            String[] parts = metadata.getColumnLabel(i).toLowerCase(Locale.ROOT).split("_");
            StringBuilder name = new StringBuilder(parts[0]);
            Arrays.stream(parts, 1, parts.length).forEach(part -> name.append(Character.toUpperCase(part.charAt(0)))
                    .append(part.substring(1)));
            Object value = rs.getObject(i);
            if (value instanceof Timestamp ts) {
                value = ts.toLocalDateTime().atOffset(CHINA);
            } else if (value instanceof LocalDateTime time) {
                value = time.atOffset(CHINA);
            } else if (value instanceof java.sql.Date date) {
                value = date.toLocalDate();
            }
            row.put(name.toString(), value);
        }
        return row;
    }
}
