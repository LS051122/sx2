package com.agri.service;

import com.agri.mapper.DatabaseHealthMapper;
import org.springframework.stereotype.Service;

@Service
public class HealthService {

    private final DatabaseHealthMapper healthMapper;

    public HealthService(DatabaseHealthMapper healthMapper) {
        this.healthMapper = healthMapper;
    }

    public void checkDatabase() {
        healthMapper.probe();
    }
}
