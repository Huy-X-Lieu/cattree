package io.github.huyxlieu.cattree.catalog;

import java.time.Instant;

public enum SaleState {
    UPCOMING, ON_SALE, SOLD_OUT, CLOSED;

    public static SaleState of(Instant now, Instant salesStartAt,
                               Instant salesEndAt, int seatsLeft){
        if(now.isBefore(salesStartAt))
            return UPCOMING;

        if(!now.isBefore(salesEndAt))
            return CLOSED;
        if(seatsLeft > 0)
            return ON_SALE;

        return SOLD_OUT;
    }
}
