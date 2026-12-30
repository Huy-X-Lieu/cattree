package io.github.huyxlieu.cattree.catalog;

public record VenueView(Long id,
                        String name,
                        VenueKind kind,
                        int capacity,
                        String addressLine1,
                        String addressLine2,
                        String city,
                        String region,
                        String postalCode,
                        String country,
                        String timeZone) {
    public static VenueView from(Venue venue){
        return new VenueView(venue.getId(),
                venue.getName(),
                venue.getKind(),
                venue.getCapacity(),
                venue.getAddressLine1(),
                venue.getAddressLine2(),
                venue.getCity(),
                venue.getRegion(),
                venue.getPostalCode(),
                venue.getCountry(),
                venue.getTimeZone());
    }
}
