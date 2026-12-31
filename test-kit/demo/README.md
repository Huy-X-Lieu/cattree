# The demo data

`demo-data.json` holds 20 users, 4 venues and 18 events, and `posters/` holds one picture for each event.
Your `DemoDataLoader` (CAT-11) puts them into an empty database.
This page has every fact that it needs. How you write it is up to you.

## The file

It’s one object with three lists. A loader reads them in this order, because each list points back to the one before it.

| List | What to know |
| --- | --- |
| `users` | `password` is plain text here. Store only its BCrypt hash. |
| `venues` | `owner` is an email, not an id. The id exists only after the insert. |
| `events` | `owner` is an email, and `venue` is a venue’s name, or `null` for an online event. `poster` is a file name in `posters/`, for CAT-20. |

Each of the twelve categories has at least one event. Eight events are free: their `priceCents` is 0.

There are no dates in the file, because dates get old. An event says how far away it is. “In 24 days, at 19:30” means the time **on a clock in the event’s `timeZone`**.

## What you add

| What | Where | Who writes it |
| --- | --- | --- |
| the data: a copy of `test-kit/demo` | the folder `demo` in the project’s root, next to `src` | given |
| the library with BCrypt | `pom.xml` | given, in S1 |
| the setting `cattree.demo-data=false` | `application.properties` | given, in S1 |
| the switch for your own computer | `~/.zshrc` | given, in S1 |
| `PasswordConfig` | package `accounts` | you |
| `DemoData`, `DemoUser`, `DemoVenue`, `DemoEvent` | package `demo` | you |
| `DemoDates` | package `demo` | you |
| `DemoDataLoader` | package `demo` | you |
| `DemoDatesTest` | package `demo` under `src/test/java` | you |
| `DemoDataAcceptanceTest`, `DemoDataIsOffAcceptanceTest` | from the kit, next to `ApiTest` | given |

**`PasswordConfig`** is a `@Configuration` class with one `@Bean` method. The method returns the interface, `PasswordEncoder`, and the object behind it is a `BCryptPasswordEncoder`. Spring doesn’t make this bean by itself. It gets a class of its own, and not a place in the loader, because register and login need the same bean on Day 3 and Day 4.

## The records follow the file

A component has exactly the name of its key in `demo-data.json`, and there’s no component for anything that isn’t in the file: no `id`, no `status`, no `createdAt`.

| Record | Its components |
| --- | --- |
| `DemoData` | three lists: `users`, `venues`, `events` |
| `DemoUser` | six texts. `phone` is often `null` |
| `DemoVenue` | `capacity` is an `int`, and the other ten are texts. `addressLine2` is often `null` |
| `DemoEvent` | `startsAt` is a `LocalTime`, because the file says `"19:30"`, a time without a day. `minAge` is an `Integer`, because it’s often `null`. The seven other numbers are `int`, and the rest are texts |

- A text such as `"HALL"` or `"ADMIN"` can stay a `String`. It goes straight into a column, and the table checks the word.
- `poster` is for CAT-20. Leave it out: Jackson skips a key that has no component.
- For the same reason, a misspelled name is no error. A text is silently `null` then, and a number stops the load.

## The rows follow the table

These are all the columns, and where each value comes from. *Now* is one single moment: ask the `Clock` once, before the first row, and use it everywhere.

| `users` | Its value |
| --- | --- |
| `email`, `first_name`, `last_name`, `phone`, `role` | from the file, as it is |
| `password_hash` | what the `PasswordEncoder` makes of `password` |
| `status` | `ACTIVE`, for everybody |
| `created_at`, `updated_at` | now |
| `id`, `last_login_at` | leave them out of the `INSERT`. MySQL counts the ids, and nobody has logged in yet |

| `venues` | Its value |
| --- | --- |
| `name`, `kind`, `capacity`, `address_line1`, `address_line2`, `city`, `region`, `postal_code`, `country`, `time_zone` | from the file, as it is |
| `owner_id` | the id of the user whose email is `owner` |
| `created_at`, `updated_at` | now |
| `id` | leave it out |

| `events` | Its value |
| --- | --- |
| `slug`, `title`, `summary`, `description`, `category`, `format`, `time_zone`, `join_url`, `organizer_name`, `min_age`, `max_per_order`, `price_cents`, `capacity` | from the file, as it is |
| `owner_id` | the id of the user whose email is `owner` |
| `venue_id` | the id of the venue whose name is `venue`. An online event has none, so it’s `NULL` |
| `starts_at` | `startsInDays` days from today, when the clock on the wall in the event’s `timeZone` says `startsAt` |
| `doors_open_at` | `doorsMinutesBefore` minutes before `starts_at` |
| `ends_at` | `minutes` minutes after `starts_at` |
| `sales_start_at` | now, plus `salesOpenInDays` days of 24 hours. −7 is a week ago, and 30 is in a month |
| `sales_end_at` | the same moment as `starts_at` |
| `seats_left` | the same number as `capacity` |
| `status`, `currency` | `PUBLISHED` and `USD`, for every event |
| `published_at`, `created_at`, `updated_at` | now |
| `id`, `poster_key`, `cancelled_at`, `cancel_reason` | leave them out. The posters come with CAT-20 |

## From an email to an id, and from a moment to a column

The file says `dana@cattree.test`, and the column wants a number. That number exists only after the insert. A query in brackets can stand where a value stands: `VALUES ((SELECT id FROM members WHERE email = ?), ?, ?)`. Or you ask for the id first, with `queryForObject`, and pass it on. Both are fine here.

Hand the `Instant` to `JdbcTemplate` as it is. The address of your database says `connectionTimeZone=UTC`, so it’s stored in UTC. Auditing doesn’t help here: it belongs to JPA, so the loader sets `created_at` and `updated_at` itself.

## What the loader promises

1. It does nothing unless `cattree.demo-data` is `true`.
2. It does nothing when `events` already has a row.
3. Either all 42 rows are there afterwards, or none.
4. When something goes wrong, it doesn’t catch the exception. The app stops, and the last `Caused by:` in the log says why.
5. When it has loaded the data, it writes one line into the log: `Demo data: 20 users, 4 venues, 18 events`.

## Two calls you may not know yet

Read a JSON file into your own records. Spring Boot has made a `JsonMapper` bean already (`tools.jackson.databind.json.JsonMapper`):

```java
DemoData data = jsonMapper.readValue(Path.of("demo/demo-data.json").toFile(), DemoData.class);
```

Turn a day and a time on a clock into an instant:

```java
Instant startsAt = LocalDate.now(zone).plusDays(days).atTime(time).atZone(zone).toInstant();
```

This line asks the computer for today’s date, so no test can say which day it is. `LocalDate.now` also takes a `Clock`, and `clock.withZone(zone)` is the same clock with another calendar on the wall.

## What to expect

- The first start takes about two seconds longer: BCrypt hashes twenty passwords, and it’s slow on purpose.
- The first event starts 16 days after you load the data. When the list on the home page gets short, empty the database and start the app again.
- `./mvnw test -Dgroups=demo` compares every row with the file. It uses the database `cattree_test`.
- The hosts, the companies and the events are invented. The posters are original drawings made for CatTree. The join link of the three online events is Zoom’s public test page, so **Join** really opens Zoom.
