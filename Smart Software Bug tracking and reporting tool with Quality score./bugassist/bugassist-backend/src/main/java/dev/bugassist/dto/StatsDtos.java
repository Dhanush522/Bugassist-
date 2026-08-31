package dev.bugassist.dto;

import java.util.List;
import java.util.Map;

public class StatsDtos {

    public record DashboardStats(
            long total, long open, long resolved, long duplicate,
            int avgQuality, Map<String, Long> byPriority, int missingInfoRate) { }

    public record AnalyticsStats(
            double avgResolutionDays, int duplicateRate, int missingInfoRate, int avgQuality,
            Map<String, Integer> fixRateByPriority,
            Map<String, Long> bugsByCategory,
            Map<String, WorkloadEntry> developerWorkload,
            List<BugTimeDto> bugTimes) { }

    public record WorkloadEntry(long open, long resolved) { }

    // time taken per bug, manager-only. days = created -> resolved (or -> now if still open), rounded to 1dp
    public record BugTimeDto(String id, String reference, String title, String status,
                             double days, boolean open) { }
}
