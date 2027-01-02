# CatTree’s demo data

When CatTree starts on an empty database, it can fill itself from this folder: 20 users, 4 venues and 18 published events. Then every page has something to show, and there are people to log in as.

This page describes the loader as it works once it’s finished. The ticket, CAT-11, builds it step by step.

## What it’s for

| You want to | Use |
| --- | --- |
| look at a feature and click through it | the demo data |
| prove that a feature works | the tests. They make their own rows, in another database |
| run a public server | neither. The passwords in this folder are public, so the demo data stays off unless somebody turns it on |

It’s only a starting point. No event is sold out, cancelled or a draft, and nobody has bought anything yet. You’ll create those cases by hand, once CatTree supports them.

## Which demo? Which database?

Four things have the same name:

| Name | What it is |
| --- | --- |
| `test-kit/demo` | the original, from the kit. The app never reads it |
| `demo` | the copy in the project’s root, next to `src`. **The app reads this one** |
| `io.github.huyxlieu.cattree.demo` | the Java package with the loader |
| the test group `demo` | the tests that check the loader |

And there are two databases:

| Database | Who fills it | When |
| --- | --- | --- |
| `cattree` | the loader | the app starts |
| `cattree_test` | the tests | you run `./mvnw test`. You never have to put anything into it |

## Turn it on and off

The setting is called `cattree.demo-data`. You can set it in three places, and each one overrides the one above it:

| Where | What to write | What it does |
| --- | --- | --- |
| `application.properties` | `cattree.demo-data=false` | off, for everybody who runs CatTree |
| `~/.zshrc` | `export CATTREE_DEMODATA=true` | on, for your own computer |
| in front of a command | `CATTREE_DEMODATA=false ./mvnw spring-boot:run` | off, for this one start |

- `CATTREE_DEMODATA` is the same setting. In an environment variable, a dot becomes `_`, and a dash disappears.
- IntelliJ reads `~/.zshrc` only when it starts. Quit it and open it again after a change.
- On Windows, type `setx CATTREE_DEMODATA true` once, and open a new terminal.

## Start over

```bash
mysql -u root -e "DROP DATABASE cattree; CREATE DATABASE cattree;"
```

If your `root` has a password, add `-p`. Then start the app: Flyway makes the tables again, and the loader fills them.

This deletes everything in `cattree`, including the rows you’ve added yourself. It’s also how you get fresh dates: the first event starts 16 days after a load, and the last one 100 days after it, so the list gets shorter over time.

## Who you can log in as

Every password is the first name in lowercase, followed by `12345`. Alice’s is `alice12345`.

| Email | Who it is |
| --- | --- |
| `alice@cattree.test`, `bob@cattree.test` | two buyers. Use both when two people want the same seat |
| `dana@cattree.test` | owns all four venues, and runs fifteen events |
| `omar@cattree.test` | runs the three online events |
| `admin@cattree.test`, `carol@cattree.test`, `will@cattree.test` | the three admins |

The other thirteen are buyers, too.

## Which event to open

| You want to see | Open |
| --- | --- |
| a concert, with a price and plenty of seats | *Desert Strings*: 600 seats, $25.00 |
| the fight for the last seat | *The One-Seat Dinner* |
| a free event, with one seat per person | *Study Room Chess* |
| a sale that hasn’t begun | *Storm Season*. Its sale opens 30 days after the load |
| an online event, and a clock in another time zone | *Postmortem Club*, in New York |
| an age limit | *The Clockmaker’s Ninth Life*, from 12 |
| an event that ends on the next day | *Build It by Breakfast*, 24 hours long |

There are twelve categories, and each of them has at least one event. Eight events are free.

## From the file to the tables

```text
demo-data.json       three lists: users, venues, events
   ↓  JsonMapper
four records         DemoData, DemoUser, DemoVenue, DemoEvent
   ↓  JdbcTemplate
three tables         users, venues, events
```

No entity takes part, and no new migration: `V1` to `V3` have made the tables.

The file is simpler than the tables, and the loader works out the rest. So a demo row is as complete as a real one, and no feature can tell them apart.

| Class | Where | Its job |
| --- | --- | --- |
| `DemoDataLoader` | package `demo` | read the file, and insert the rows |
| `DemoData`, `DemoUser`, `DemoVenue`, `DemoEvent` | package `demo` | one record for the whole file, and one for each kind of entry |
| `DemoDates` | package `demo` | turn “in 24 days, at 19:30” into an `Instant` |
| `PasswordConfig` | package `accounts` | one `@Bean` method: it returns a `PasswordEncoder`, and the object behind it is a `BCryptPasswordEncoder`. Register and login need the same bean, so it doesn’t belong to the loader |
| `DemoDatesTest` | package `demo`, under `src/test/java` | check the dates, without Spring |
| `DemoDataAcceptanceTest`, `DemoDataIsOffAcceptanceTest` | from the kit, next to `ApiTest` | compare every row with the file |

BCrypt comes from `spring-security-crypto`, which is in `pom.xml` for this. Spring Boot doesn’t make a `PasswordEncoder` by itself.

### The file

It’s one object with three lists. The loader reads them in this order, because each list points back to the one before it.

| List | What to know |
| --- | --- |
| `users` | `password` is plain text here. Only its BCrypt hash goes into the table |
| `venues` | `owner` is an email, because nobody knows the id before the insert |
| `events` | `owner` is an email, too. `venue` is the name of a venue, or `null` for an online event. `poster` is the event’s picture in `posters/`, for CAT-20 |

There are no dates in the file, because dates get old. An event says how far away it is. “In 24 days, at 19:30” means the time **on a clock in the event’s `timeZone`**.

### The records follow the file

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

### The rows follow the table

These are all the columns, and where each value comes from. *Now* is one single moment: ask the `Clock` once, before the first row, and use it everywhere.

| `users`, 11 columns | Its value |
| --- | --- |
| `email`, `first_name`, `last_name`, `phone`, `role` | from the file, as it is |
| `password_hash` | what the `PasswordEncoder` makes of `password` |
| `status` | `ACTIVE`, for everybody |
| `created_at`, `updated_at` | now |
| `id`, `last_login_at` | leave them out of the `INSERT`. MySQL counts the ids, and nobody has logged in yet |

| `venues`, 14 columns | Its value |
| --- | --- |
| `name`, `kind`, `capacity`, `address_line1`, `address_line2`, `city`, `region`, `postal_code`, `country`, `time_zone` | from the file, as it is |
| `owner_id` | the id of the user whose email is `owner` |
| `created_at`, `updated_at` | now |
| `id` | leave it out |

`events` is the long one. Of its 30 columns, 13 are copied, 2 are looked up, 5 are worked out from the times, 6 are set by the loader, and 4 stay out of the `INSERT`.

| `events`, 30 columns | Its value |
| --- | --- |
| **Copied** | |
| `slug`, `title`, `summary`, `description`, `category`, `format`, `time_zone`, `join_url`, `organizer_name`, `min_age`, `max_per_order`, `price_cents`, `capacity` | from the file, as it is |
| **Looked up** | |
| `owner_id` | the id of the user whose email is `owner` |
| `venue_id` | the id of the venue whose name is `venue`. An online event has none, so it’s `NULL` |
| **Worked out** | |
| `starts_at` | `startsInDays` days from today, when the clock on the wall in the event’s `timeZone` says `startsAt` |
| `doors_open_at` | `doorsMinutesBefore` minutes before `starts_at` |
| `ends_at` | `minutes` minutes after `starts_at` |
| `sales_start_at` | now, plus `salesOpenInDays` days of 24 hours. −7 is a week ago, and 30 is in a month |
| `sales_end_at` | the same moment as `starts_at` |
| **Set by the loader** | |
| `seats_left` | the same number as `capacity` |
| `status`, `currency` | `PUBLISHED` and `USD`, for every event |
| `published_at`, `created_at`, `updated_at` | now |
| **Left out** | |
| `id`, `poster_key`, `cancelled_at`, `cancel_reason` | leave them out of the `INSERT`. The posters come with CAT-20 |

### From an email to an id, and from a moment to a column

The file says `dana@cattree.test`, and the column wants a number. That number exists only after the insert. A query in parentheses can take the place of a value: `VALUES ((SELECT id FROM members WHERE email = ?), ?, ?)`. Or you look the id up first, with `queryForObject`, and pass it on. Both are fine here. The email itself never ends up in `venues` or `events`.

Pass the `Instant` to `JdbcTemplate` as it is. The address of your database says `connectionTimeZone=UTC`, so it’s stored in UTC. Auditing doesn’t help here: it belongs to JPA, so the loader sets `created_at` and `updated_at` itself.

### Two calls you may not know yet

Read a JSON file into your own records. Spring Boot has made a `JsonMapper` bean already (`tools.jackson.databind.json.JsonMapper`):

```java
DemoData data = jsonMapper.readValue(Path.of("demo/demo-data.json").toFile(), DemoData.class);
```

Turn a day and a time on a clock into an instant:

```java
Instant startsAt = LocalDate.now(zone).plusDays(days).atTime(time).atZone(zone).toInstant();
```

This line asks the computer for today’s date, so no test can say which day it is. `LocalDate.now` also takes a `Clock`, and `clock.withZone(zone)` is the same clock with another calendar on the wall.

## What the loader promises

1. It does nothing unless `cattree.demo-data` is `true`.
2. It does nothing when `events` already has a row.
3. Either all 42 rows are there afterwards, or none.
4. When something goes wrong, it doesn’t catch the exception. The app stops, and the last `Caused by:` in the log says why.
5. When it has loaded the data, it writes one line into the log: `Demo data: 20 users, 4 venues, 18 events`.

## Check it

| Do this | You see |
| --- | --- |
| start the app on an empty database | the line from promise 5. This start takes about two seconds longer: BCrypt hashes twenty passwords, and it’s slow on purpose |
| start it again | no such line, and the same 42 rows |
| open `http://localhost:8080/api/events` | eighteen events, *Study Room Chess* first |
| `./mvnw test -Dgroups=demo` | eight tests, all green |

To count the rows, run this in `cattree`. It answers 20, 4 and 18:

```sql
SELECT (SELECT COUNT(*) FROM users)  AS users,
       (SELECT COUNT(*) FROM venues) AS venues,
       (SELECT COUNT(*) FROM events) AS events;
```

## When it surprises you

| What you see | Why |
| --- | --- |
| `application.properties` says `false`, and the data is loaded anyway | `~/.zshrc` says `true`, and that overrides the file |
| no line in the log, and no rows | the setting is `false` in the place you’ve started the app from. IntelliJ may still have the old value |
| no line in the log, but the rows are there | they’re from an earlier start. That’s promise 2 |
| `Duplicate entry 'admin@cattree.test' for key 'users.uk_users_email'` | the users are there already, but no events. Start over |
| `demo/demo-data.json (No such file or directory)` | the app looks for the file from the folder it was started in. That has to be the project’s root |

## What’s real and what isn’t

The people, the hosts, the companies and the events are invented. The posters are original drawings made for CatTree. The join link of the three online events is Zoom’s public test page, so **Join** really opens Zoom.
