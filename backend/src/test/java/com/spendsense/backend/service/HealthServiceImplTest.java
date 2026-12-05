package com.spendsense.backend.service;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.jdbc.core.JdbcTemplate;

import com.spendsense.backend.service.impl.HealthServiceImpl;

@ExtendWith(MockitoExtension.class)
class HealthServiceImplTest {

	@Mock
	private JdbcTemplate jdbcTemplate;

	@InjectMocks
	private HealthServiceImpl healthService;

	@Test
	void reportsDatabaseAvailableWhenProbeSucceeds() {
		when(jdbcTemplate.queryForObject(eq("SELECT 1"), eq(Integer.class))).thenReturn(1);

		assertTrue(healthService.isDatabaseAvailable());
	}

	@Test
	void reportsDatabaseUnavailableWhenProbeFails() {
		when(jdbcTemplate.queryForObject(eq("SELECT 1"), eq(Integer.class)))
				.thenThrow(new DataAccessResourceFailureException("private connection detail"));

		assertFalse(healthService.isDatabaseAvailable());
	}
}
