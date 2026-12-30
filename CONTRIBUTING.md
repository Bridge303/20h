<!-- A contributing guide answers: how do I work on this?
     Cover the route from issue to merged code, plus the rules a reviewer will check. -->

# Contributing to 20h

Every change starts with an issue. First get the back-end running with the [README](README.md).

## From issue to merge

1. Pick an issue on the board, or write one with the problem, what to do, and when it is done.
2. Make a branch from `Back-end` for server work. Name it after the issue: `48-location-endpoint`.
3. Write the code and the tests.
4. Run `.\gradlew test` with the database variables set.
5. Push, and open a pull request into `Back-end`. Put `Closes #48` in the description (recommended).
6. Ask a teammate to review it. Merge when the checks are green (recommended).

App work happens on the `UI` branch. We merge branches and don't rebase them.

Ask the person who wrote a table or class before you change it.

## Commits

Use a short title that says what changed, then a list like in the example below :


```
Check and save incoming locations

Added:
- saveMyLocation: refuses coordinates that can't exist
- 6 tests for saving locations

Removed:
- getNewLocation (only returned test data)
```

The headings are Added, Updated and Removed. Leave out the ones you don't need.

## Rules for the code

| Rule | Why |
| --- | --- |
| SQL only goes in `Repository/` | One place to look when a table changes |
| Always use `?` in a query, never paste a value into the text | Prevents SQL injection |
| The acting person comes from the `Session` | An ID in a request can be faked ([ADR 0004](Documentation/Back-end/adr-(Decisions-records)/0004-acting-user-from-session.md)) |
| Store times in UTC, in `DATETIME` columns | See [ADR 0003](Documentation/Back-end/adr-(Decisions-records)/0003-datetime-in-utc.md) |
| Never store or print a plain password | Only `PasswordHasher.hash` output goes in the database |
| Login errors never say whether an email exists | Otherwise strangers can find out who has an account |

## Tests

Tests may be generated with AI, but you have to be able to explain what each one checks.

Tests that use MySQL are skipped when `DB_URL` is not set. That includes GitHub Actions, so a green check there does not prove that the database code works. Run them on your own machine and make sure the report shows 0 skipped.

Base a new database test on `LinkTestBase`. It creates three accounts before each test and deletes them afterwards.

## What never goes in the repo

The repo is public. Keep out passwords, tokens, `.env` files, database backups, IP addresses and real people's locations.

## When you make a big choice

If a choice is hard to undo, write a decision record. Copy [the template](Documentation/Back-end/adr-(Decisions-records)/template.md), use the next number, and add it to the same pull request.

If a choice is made for a specific reason make sure to write a decision record.

Changes that a user or teammate would notice also get a line under "Unreleased" in the [changelog](CHANGELOG.md).
