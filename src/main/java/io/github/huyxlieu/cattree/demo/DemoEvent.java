package io.github.huyxlieu.cattree.demo;

import java.time.LocalTime;

public record DemoEvent(
    String slug,
    String title,
    String summary,
    String description,
    String category,
    String format,
    String owner,
    String venue,
    String timeZone,
    String joinUrl,
    String organizerName,
    int startsInDays,
    LocalTime startsAt,
    int doorsMinutesBefore,
    int salesOpenInDays,
    int minutes,
    Integer minAge,
    int maxPerOrder,
    int priceCents,
    int capacity,
    String poster
) { }
