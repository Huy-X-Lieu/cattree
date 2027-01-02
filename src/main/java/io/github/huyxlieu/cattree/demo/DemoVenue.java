package io.github.huyxlieu.cattree.demo;

import jakarta.annotation.Nullable;

public record DemoVenue(
        String owner,
        String name,
        String kind,
        int capacity,
        String addressLine1,
        @Nullable String addressLine2,
        String city,
        String region,
        String postalCode,
        String country,
        String timeZone
) { }
