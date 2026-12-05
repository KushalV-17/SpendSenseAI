package com.spendsense.backend.service.impl;

import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import com.spendsense.backend.service.HealthService;

@Service
public class HealthServiceImpl implements HealthService {

	private final JdbcTemplate jdbcTemplate;

	public HealthServiceImpl(JdbcTemplate jdbcTemplate) {
		this.jdbcTemplate = jdbcTemplate;
	}

	@Override
	public boolean isDatabaseAvailable() {
		try {
			jdbcTemplate.queryForObject("SELECT 1", Integer.class);
			return true;
		} catch (DataAccessException exception) {
			return false;
		}
	}
}
