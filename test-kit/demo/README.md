# The demo data

`demo-data.json` holds 20 users, 4 venues and 12 events, and `posters/` holds one picture for each event.
Your `DemoDataLoader` puts them into an empty database.

Copy this folder into your project first: `cp -r test-kit/demo demo`

## The file

It’s one object with three lists. A loader reads them in this order, because each list points back to the one before it.

| List | What to know |
| --- | --- |
| `users` | `password` is plain text here. Store only its BCrypt hash. |
| `venues` | `owner` is an email, not an id. The id exists only after the insert. |
| `events` | `owner` is an email, and `venue` is a venue’s name, or `null` for an online event. `poster` is a file name in `posters/`. |

Every event is `PUBLISHED`, in `USD`, with `seats_left` equal to `capacity`.

## The times

There are no dates in the file, because dates get old. An event says how far away it is:

| Field | Meaning |
| --- | --- |
| `startsInDays`, `startsAt` | so many days from today, at that time **on a clock in the event’s `timeZone`** |
| `doorsMinutesBefore`, `minutes` | the doors open so many minutes before the start; the event lasts so many minutes |
| `salesOpenInDays` | −7 means a week ago, and 30 means in a month. Sales end at the start. |

## Three calls you may not know yet

Read a JSON file into your own records. Spring Boot has a `JsonMapper` bean (`tools.jackson.databind.json.JsonMapper`):

```java
DemoData data = jsonMapper.readValue(Path.of("demo/demo-data.json").toFile(), DemoData.class);
```

Turn a day and a time on a clock into an instant:

```java
Instant startsAt = LocalDate.now(zone).plusDays(days).atTime(time).atZone(zone).toInstant();
```

Hand an instant to `JdbcTemplate` as UTC:

```java
LocalDateTime utc = LocalDateTime.ofInstant(startsAt, ZoneOffset.UTC);
```

## What to expect

The first event starts 16 days after you load the data. When the list on the home page gets short, empty the database and start the app again.

The first start takes about two seconds longer: BCrypt hashes twenty passwords, and it’s slow on purpose.

The posters are original drawings made for CatTree. The join link of the two online events is Zoom’s public test page, so **Join** really opens Zoom.
