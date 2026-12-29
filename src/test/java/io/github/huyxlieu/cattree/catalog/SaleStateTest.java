package io.github.huyxlieu.cattree.catalog;

import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

public class SaleStateTest {

    private static final Instant START = Instant.parse("2027-01-02T00:00:00Z");
    private static final Instant END = Instant.parse("2027-02-01T00:00:00Z");

    @Test
    void beforeTheWindowIsUpcoming(){
        Instant now = Instant.parse("2027-01-01T00:00:00Z");
        assertThat(SaleState.of(now, START, END, 10)).isEqualTo(SaleState.UPCOMING);
    }

    @Test
    void whenTheWindowStartsWithSeatsIsOnSale(){
        Instant now = Instant.parse("2027-01-02T00:00:00Z");
        assertThat(SaleState.of(now, START, END, 10)).isEqualTo(SaleState.ON_SALE);
    }

    @Test
    void insideTheWindowWithNoSeatsIsSoldOut(){
        Instant now = Instant.parse("2027-01-15T00:00:00Z");
        assertThat(SaleState.of(now, START, END, 0)).isEqualTo(SaleState.SOLD_OUT);
    }

    @Test
    void whenTheWindowEndsIsClosed(){
        Instant now = Instant.parse("2027-02-01T00:00:00Z");
        assertThat(SaleState.of(now, START, END, 10)).isEqualTo(SaleState.CLOSED);
    }

    @Test
    void afterTheWindowWithNoSeatsIsClosed(){
        Instant now = Instant.parse("2027-03-01T00:00:00Z");
        assertThat(SaleState.of(now, START, END, 0)).isEqualTo(SaleState.CLOSED);
    }
}
