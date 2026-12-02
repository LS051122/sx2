package com.agri.farm;

import com.agri.common.BizException;
import com.agri.common.EntityLookup;
import com.agri.common.Paging;
import com.agri.common.Paging.PageResult;
import com.agri.common.Times;
import com.agri.data.AlertMapper;
import com.agri.data.PlotMapper;
import com.agri.data.RoleMapper;
import com.agri.data.UserMapper;
import com.agri.data.Tables.Alert;
import com.agri.data.Tables.Plot;
import com.agri.system.Access;
import com.agri.system.AuditService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import java.time.Clock;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import static com.agri.data.Values.AlertStatus.ACTIVE;
import static com.agri.data.Values.PlotStatus.ALERT;
import static com.agri.data.Values.PlotStatus.NORMAL;
import static com.agri.data.Values.RoleCode.*;
import static com.agri.farm.FarmDtos.*;

@Service
@RequiredArgsConstructor
public class PlotService {
    private static final long DEFAULT_PARK_ID = 1L;

    private final PlotMapper plots;
    private final AlertMapper alerts;
    private final UserMapper users;
    private final RoleMapper roles;
    private final Access access;
    private final AuditService audit;
    private final Clock clock;

    @Transactional(readOnly = true)
    public PageResult<PlotView> page(Paging paging, Long plotId) {
        var actor = access.require("plot:read", ADMIN, OPS, FARMER, REGULATOR);
        var query = new QueryWrapper<Plot>().orderByAsc("id");
        actor.scope(query, "id", plotId);
        if (paging.hasKeyword()) {
            query.like("name", paging.keyword());
        }
        var page = plots.selectPage(paging.page(), query);
        var ids = page.getRecords().stream().map(Plot::getId).toList();
        Set<Long> alerted = ids.isEmpty() ? Set.of() : alerts.selectList(activeAlerts().select("DISTINCT plot_id")
                .in("plot_id", ids)).stream().map(Alert::getPlotId).collect(Collectors.toSet());
        return PageResult.map(page, plot -> view(plot, alerted.contains(plot.getId())));
    }

    public PlotView detail(long id) {
        access.require("plot:read", ADMIN, OPS, FARMER, REGULATOR).checkPlot(id);
        var plot = find(id);
        return view(plot, alerts.exists(activeAlerts().eq("plot_id", id)));
    }

    @Transactional
    public long create(PlotInput input) {
        var actor = access.require("plot:write", ADMIN);
        roles.lockCatalog();
        var plot = new Plot();
        apply(plot, input);
        plot.setParkId(DEFAULT_PARK_ID);
        plot.setCreatedAt(Times.now(clock));
        plot.setUpdatedAt(plot.getCreatedAt());
        plots.insert(plot);
        audit.record(actor.id(), "plot:create", "PLOT", plot.getId());
        return plot.getId();
    }

    @Transactional
    public void update(long id, PlotInput input) {
        var actor = access.require("plot:write", ADMIN);
        roles.lockCatalog();
        var plot = find(id);
        apply(plot, input);
        plot.setUpdatedAt(Times.now(clock));
        plots.updateById(plot);
        audit.record(actor.id(), "plot:update", "PLOT", id);
    }

    @Transactional
    public void delete(long id) {
        var actor = access.require("plot:write", ADMIN);
        if (plots.deleteById(id) == 0) {
            throw BizException.notFound("地块");
        }
        audit.record(actor.id(), "plot:delete", "PLOT", id);
    }

    public Plot find(long id) {
        return EntityLookup.require(plots, id, "地块", false);
    }

    private void apply(Plot plot, PlotInput input) {
        if ((input.longitude() == null) != (input.latitude() == null)) {
            throw BizException.badRequest("经纬度必须同时填写或同时留空");
        }
        if (!users.isEnabledFarmer(input.farmerId())) {
            throw BizException.badRequest("地块归属必须是已启用的农户");
        }
        plot.setName(input.name());
        plot.setCropType(input.cropType());
        plot.setArea(input.area());
        plot.setLocation(input.location());
        plot.setLongitude(input.longitude());
        plot.setLatitude(input.latitude());
        plot.setFarmerId(input.farmerId());
    }

    private QueryWrapper<Alert> activeAlerts() {
        return new QueryWrapper<Alert>().in("status", ACTIVE);
    }

    private PlotView view(Plot plot, boolean active) {
        return new PlotView(plot.getId(), plot.getName(), plot.getCropType(), plot.getArea(), plot.getLocation(),
                plot.getLongitude(), plot.getLatitude(), plot.getFarmerId(), active ? ALERT : NORMAL,
                Times.api(plot.getCreatedAt()), Times.api(plot.getUpdatedAt()));
    }
}
