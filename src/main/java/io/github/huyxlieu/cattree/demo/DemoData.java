package io.github.huyxlieu.cattree.demo;

import io.github.huyxlieu.cattree.catalog.Event;
import io.github.huyxlieu.cattree.catalog.Venue;

import java.util.List;

public record DemoData(List<DemoUser> users, List<DemoVenue> venues, List<DemoEvent> events) {
}
