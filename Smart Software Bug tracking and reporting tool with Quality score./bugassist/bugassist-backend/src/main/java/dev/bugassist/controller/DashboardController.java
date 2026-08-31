package dev.bugassist.controller;

import dev.bugassist.dto.StatsDtos.*;
import dev.bugassist.service.DashboardService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/stats")
public class DashboardController {

    private final DashboardService dashboardService;
    public DashboardController(DashboardService dashboardService) { this.dashboardService = dashboardService; }

    @GetMapping("/dashboard")
    public DashboardStats dashboard() { return dashboardService.dashboard(); }

    @GetMapping("/analytics")
    @PreAuthorize("hasAnyRole('DEVELOPER','ADMIN','PROJECT_MANAGER')")
    public AnalyticsStats analytics() { return dashboardService.analytics(); }
}
