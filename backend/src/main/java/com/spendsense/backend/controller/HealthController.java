package com.spendsense.backend.controller;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import com.spendsense.backend.dto.response.HealthResponse;
import com.spendsense.backend.service.HealthService;

@RestController
public class HealthController {

	private final HealthService healthService;

	public HealthController(HealthService healthService) {
		this.healthService = healthService;
	}

	@GetMapping("/health")
	public ResponseEntity<HealthResponse> health() {
		boolean databaseAvailable = healthService.isDatabaseAvailable();
		HealthResponse response = databaseAvailable
				? new HealthResponse("UP", "UP")
				: new HealthResponse("DOWN", "DOWN");
		HttpStatus status = databaseAvailable ? HttpStatus.OK : HttpStatus.SERVICE_UNAVAILABLE;
		return ResponseEntity.status(status).body(response);
	}
}
