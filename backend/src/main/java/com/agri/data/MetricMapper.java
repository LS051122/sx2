package com.agri.data;

import com.agri.data.Tables.Metric;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.agri.data.Values.MetricCode;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface MetricMapper extends BaseMapper<Metric> {
    @Select("""
            SELECT m.* FROM device_metric m
            WHERE m.device_id = #{id} AND NOT EXISTS (
                SELECT 1 FROM device_metric newer
                WHERE newer.device_id = m.device_id AND newer.metric_code = m.metric_code
                  AND newer.collected_at > m.collected_at
            )
            ORDER BY m.metric_code
            """)
    List<Metric> latest(long id);

    record TrendSample(LocalDateTime collectedAt, BigDecimal value) {}

    @Select("""
            <script>
            SELECT m.collected_at, AVG(m.value) AS value
            FROM device_metric m JOIN device d ON d.id = m.device_id
            WHERE m.metric_code = #{metric} AND m.quality = 'VALID' AND m.value IS NOT NULL
              AND m.collected_at &gt;= #{start} AND m.collected_at &lt; #{end}
            <if test="plotId != null">AND d.plot_id = #{plotId}</if>
            <if test="plotIds != null">
              AND d.plot_id IN
              <foreach collection="plotIds" item="id" open="(" separator="," close=")">#{id}</foreach>
            </if>
            GROUP BY m.collected_at
            ORDER BY m.collected_at
            </script>
            """)
    List<TrendSample> trend(@Param("metric") MetricCode metric, @Param("start") LocalDateTime start,
                            @Param("end") LocalDateTime end, @Param("plotId") Long plotId,
                            @Param("plotIds") Set<Long> plotIds);
}
