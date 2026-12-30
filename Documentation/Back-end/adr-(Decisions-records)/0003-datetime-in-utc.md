# 0003. Store times as DATETIME in UTC, not TIMESTAMP

Status: Accepted
Date: December 2026

## Context

The app decides on an alert by comparing times, so a wrong hour gives a false alarm or a late one. Belgium changes its clock twice a year.

MySQL has two types that fit. `TIMESTAMP` converts to UTC by itself but stops in January 2038. `DATETIME` runs until the year 9999 but stores exactly what it is given.

## Decision

All time columns are `DATETIME`, and every time we store is in UTC.

## Options

| Option | For | Against |
| --- | --- | --- |
| `DATETIME` in UTC | No 2038 limit | We have to keep everything in UTC ourselves |
| `TIMESTAMP` | MySQL converts to UTC for us | Stops working in 2038 |

## Consequences

Kotlin code uses `LocalDateTime.now(ZoneOffset.UTC)`. Plain `LocalDateTime.now()` would store Belgian time and shift alerts by one or two hours.

`DB_URL` needs `connectionTimeZone=UTC&forceConnectionTimeZoneToSession=true`. Without it, columns that default to the current time can end up in local time.

The app has to convert to local time when it shows a time to someone.
