package com.ras.common.dto;

public final class History {
    private History() {}

    public record Usage(String app, long durationMs) {}
    public record Query(String client, String category, long from, long until, long beforeId) {}
    public record Event(long id, long time, String client, String category, String action,
                        String result, long durationMs) {}
}
