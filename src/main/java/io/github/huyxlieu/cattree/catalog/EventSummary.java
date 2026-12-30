package io.github.huyxlieu.cattree.catalog;

import jakarta.annotation.Nullable;

import java.time.Instant;

public record EventSummary(
        Long id,
        String slug,
        String title,
        String summary,
        EventCategory category,
        EventFormat format,
        Instant startsAt,
        @Nullable String venueName,
        @Nullable String city,
        String timeZone,
        Integer priceCents,
        String currency,
        Integer seatsLeft,
        SaleState saleState,
        String posterUrl
) {
    public static EventSummary from(Event event, Instant now){
        String posterUrl = null;
        String venueName = null;
        String city = null;

        if(event.getVenue() != null){
            Venue venue = event.getVenue();
            venueName = venue.getName();
            city = venue.getCity();
        }

        if(event.getPosterKey() != null){
            posterUrl = "/api/posters/" + event.getPosterKey();
        }
        return new EventSummary(
                event.getId(),
                event.getSlug(),
                event.getTitle(),
                event.getSummary(),
                event.getCategory(),
                event.getFormat(),
                event.getStartsAt(),
                venueName,
                city,
                event.getTimeZone(),
                event.getPriceCents(),
                event.getCurrency(),
                event.getSeatsLeft(),
                SaleState.of(now, event.getSalesStartAt(), event.getSalesEndAt(), event.getSeatsLeft()),
                posterUrl
        );
    }
}
