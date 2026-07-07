package dev.bugassist.dto;

import java.util.Map;

public class StatsDtos {

    public record DashboardStats(
            long total, long open, long resolved, long duplicate,
            int avgQuality, Map<String, Long> byPriority, int missingInfoRate) { }

    public record AnalyticsStats(
            double avgResolutionDays, int duplicateRate, int missingInfoRate, int avgQuality,
            Map<String, Integer> fixRateByPriority,
            Map<String, Long> bugsByCategory,
            Map<String, WorkloadEntry> developerWorkload) { }

    public record WorkloadEntry(long open, long resolved) { }
}
