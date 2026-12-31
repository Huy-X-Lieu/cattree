# CatTree’s test kit

Everything here comes from Claude: the tests, the demo data, the HTML and CSS of the pages, and the configuration.
Everything that isn’t here is yours: every migration, entity, controller, service, repository and query, and every script that runs on the pages.

Unzip it into `cattree`, next to `src`, and commit it. Copy a folder on the day you need it.
The commands below run in the project’s root folder. On Windows, use Git Bash for them.

| Folder | Day | Copy it | Then |
| --- | --- | --- | --- |
| `backlog` | 1 | nothing to copy | `java test-kit/backlog/LoadIssues.java` shows what it would do, and `--go` does it |
| `backlog/browser` | from Day 3 on | nothing to copy | the same program with `--browser`, and then with `--browser --go` |
| `github` | 1 | `mkdir -p .github && cp -r test-kit/github/. .github/` | GitHub offers these templates for every new issue and pull request |
| `acceptance/health` | 1 | see below | `./mvnw test -Dgroups=health` |
| `acceptance/catalog` | 3 | see below | `./mvnw test -Dgroups=catalog` |
| `ci` | 3 | `mkdir -p .github/workflows && cp test-kit/ci/ci.yml .github/workflows/` | push, and look at the Actions tab |
| `demo` | 3 | `cp -r test-kit/demo demo` | its own `README.md` explains the file, and names the source of every column |
| `acceptance/demo` | 3 | see below | `./mvnw test -Dgroups=demo` |
| `acceptance/accounts` | 3 and 4 | see below | the group with the same name, and so on for the next ones |
| `acceptance/organizer` | 4 and 5 | see below | |
| `acceptance/sales` | 6 to 8 | see below | |
| `acceptance/expiry` | 8 | see below | |
| `pages` | Sunday, Jan 3 | `cp -r test-kit/pages/. src/main/resources/static/` | `http://localhost:8080/` |
| `manual-checks.md` | Sunday, Jan 3 | `mkdir -p docs && cp test-kit/manual-checks.md docs/` | the rows that each of your scripts names; 1 to 30 on Day 9, all of them at Gate B |
| `acceptance/races` | 9 | see below | write down what you expect, and only then run it |
| `acceptance/packages` | 9 | see below, and add ArchUnit to `pom.xml` | make it fail once |
| `acceptance/security`, `editing`, `cancel` | 11 | see below | |
| `acceptance/retry` | 12 and 13 | see below | |
| `ship` | Ship it | the Ship it page says where each file goes | |
| `infra` | from Phase F on | `cp -r test-kit/infra/compose.yaml test-kit/infra/nginx.conf test-kit/infra/s3.json test-kit/infra/login .` | `echo "COMPOSE_PROFILES=fliers" >> .env`, then `docker compose up -d` |
| `infra/k8s` | 19 | `cp -r test-kit/infra/k8s k8s` | the Phase C page |
| `rush` | from Phase K on | `cp -r test-kit/rush load` | the Rush scenarios tab |
| `zoom` | Phase O | see below | `FakeZoom` is a helper, not a test |

## The backlog

`backlog/issues` holds 142 pieces of work, from `CAT-1` to `CAT-142`. `LoadIssues.java` puts them into GitHub Issues, with labels and milestones.
Run it before your first pull request. Issues and pull requests share one counter, so in a new repository CAT-17 becomes #17.
Afterwards, GitHub is right and these files are history.

`backlog/browser` holds twelve more, from `JS 1` to `JS 12`, for the scripts of the pages. GitHub gives them the next free numbers.
`java test-kit/backlog/LoadIssues.java --browser --go` loads them. It also gives eight older issues their new text (CAT-11, 20, 33, 39, 68, 97, 124 and 135), unless you’ve changed them yourself.

## The acceptance tests

Each folder in `acceptance` checks the acceptance criteria of a few issues.

Day 1 needs one more file, the test profile:

```sh
mkdir -p src/test/resources
cp test-kit/acceptance/health/application-test.properties src/test/resources/
```

After that, each group is one line:

```sh
cp test-kit/acceptance/health/*.java src/test/java/io/github/huyxlieu/cattree/
cp test-kit/acceptance/catalog/*.java src/test/java/io/github/huyxlieu/cattree/
```

`./mvnw test -Dgroups=acceptance` runs all of those that you have copied so far.

Three things to know before you trust them:

- They call your app over HTTP, the way a browser does, and never your classes. Name your classes as you like. Two exceptions look at packages, so keep the package names from the Spec: the `demo` tests call the runner in your package `demo`, and `PackageTest` on Day 9 checks who uses whom.
- They run against the database `cattree_test`, and each test makes its own rows. Your own data is never touched. The `demo` tests empty `cattree_test` before and after each run.
- They passed against a private reference version, on Java 25, Spring Boot 4.2.1 and MySQL 9.7. When one is red, read its name first, then the assertion, and then your code.

There are 84 of them, 73 for Phase A and 11 for Phase B.
Don’t change a test to make it green. If you’re sure that a test is wrong, show it to Claude together with the line of the Spec that it breaks.
The only edit they ever get comes on Day 12, when `@Import(ContainersConfig.class)` goes onto `ApiTest` and `HealthAcceptanceTest`.

## The pages

Thirteen HTML pages, one `style.css` and a logo. They use no framework, and nothing has to be built.
Their JavaScript is yours, on the two JavaScript Sundays and in the semester. The page *The browser · JS 1–12* in the Feature guide has the contract of every script.

`pages/claude` holds seven stand-ins, so that the site works before yours do. Each page names them in its head, below a comment with the line for your own script.
Read a stand-in only after your own version works. If a gate comes closer than your script, let the stand-in run.

All pages were walked in a real browser against the reference version, as a visitor, a buyer, an organizer, a helper at the door and an admin, on a desktop and on a phone-sized screen: 61 checks.
They wear the look you gave version 1 in your own spec sheet: navy on white, one panel of rows, and red only where a seat is at stake. The values stand at the top of `style.css`.
The pages of the later phases come when you open those phases.

## The infrastructure

`compose.yaml` starts the servers of the later phases on your own computer. Each phase adds a word to `COMPOSE_PROFILES` in the file `.env`:
`fliers` (F), `events` and `redis` and `mysql` (C), `login` (K), `watch` (H), `video` (V).
`.env` never goes into Git, so check that `.gitignore` names it.

`mongo-users.js` waits for Phase S. It gives MongoDB its first users, one of whom may only add to the audit log. The commands stand on that phase’s page.

## What isn’t tested

`LoadIssues.java` ran with the real `gh` against a stand-in for GitHub, and never against GitHub itself. That’s why it changes nothing without `--go`.
The files in `ship` ran on one computer, and never on a real server with a real domain. The first try on your server is yours.
The camera button in the stand-in for the door needs Chrome on a phone or a Mac, and nobody has tried it on a real one yet.
