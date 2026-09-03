package dev.bugassist.controller;

import dev.bugassist.dto.StatsDtos.*;
import dev.bugassist.service.DashboardService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

// Essential 10 + Desirable 3: the two stats endpoints the dashboard/analytics pages call
@RestController
@RequestMapping("/api/stats")
public class DashboardController {

    private final DashboardService dashboardService;
    public DashboardController(DashboardService dashboardService) { this.dashboardService = dashboardService; }

    // Essential 10: main dashboard totals/counts
    @GetMapping("/dashboard")
    public DashboardStats dashboard() { return dashboardService.dashboard(); }

    // Desirable 3: the deeper analytics - reporters don't get this one
    @GetMapping("/analytics")
    @PreAuthorize("hasAnyRole('DEVELOPER','ADMIN','PROJECT_MANAGER')")
    public AnalyticsStats analytics() { return dashboardService.analytics(); }
}
