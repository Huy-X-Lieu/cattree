package io.github.huyxlieu.cattree.catalog;

import jakarta.annotation.Nullable;

import java.time.Instant;

public record EventView(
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
        String posterUrl,
        String description,
        String organizerName,
        Instant doorsOpenAt,
        Instant endsAt,
        Instant salesStartAt,
        Instant salesEndAt,
        @Nullable Integer minAge,
        Integer maxPerOrder,
        Integer capacity,
        EventStatus status,
        @Nullable VenueView venue
) {
    public static EventView from(Event event, Instant now){
        VenueView venue = null;
        String posterUrl = null;
        String venueName = null;
        String city = null;

        if(event.getVenue() != null){
            venue = VenueView.from(event.getVenue());
            venueName = venue.name();
            city = venue.city();
        }
        if(event.getPosterKey() != null){
            posterUrl = "/api/posters/" + event.getPosterKey();
        }

        return new EventView(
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
                posterUrl,
                event.getDescription(),
                event.getOrganizerName(),
                event.getDoorsOpenAt(),
                event.getEndsAt(),
                event.getSalesStartAt(),
                event.getSalesEndAt(),
                event.getMinAge(),
                event.getMaxPerOrder(),
                event.getCapacity(),
                event.getStatus(),
                venue
        );
    }
}