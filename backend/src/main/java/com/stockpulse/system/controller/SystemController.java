package com.stockpulse.system.controller;

import com.stockpulse.common.api.ApiResponse;
import com.stockpulse.system.dto.SystemInfoResponse;
import com.stockpulse.system.service.SystemInfoService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/system")
@Tag(name = "System", description = "Application status and configuration visible to clients")
public class SystemController {

    private final SystemInfoService systemInfoService;

    public SystemController(SystemInfoService systemInfoService) {
        this.systemInfoService = systemInfoService;
    }

    @GetMapping("/info")
    @SecurityRequirements // none: readable without signing in
    @Operation(summary = "Application version, database schema version and market data mode")
    public ApiResponse<SystemInfoResponse> info() {
        return ApiResponse.ok(systemInfoService.getInfo());
    }
}
