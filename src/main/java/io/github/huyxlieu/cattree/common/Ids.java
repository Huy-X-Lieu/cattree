package io.github.huyxlieu.cattree.common;

public final class Ids {
    private Ids(){}
    public static long parseStringIdToLong(String id) {
        try {
            return Long.parseLong(id);
        } catch (NumberFormatException _) {
            throw new NotFoundException("EVENT_NOT_FOUND", "Event not found.");
        }
    }
}
