<!-- Architecture answers: how do the parts fit together?
     Describe the parts, how data moves between them, and what is missing. Leave out single functions; those go in api.md. -->

# Architecture

The phone sends its location to a Kotlin server, and the server stores it in MySQL. Supervisors get access through links between accounts. The phone app and the server are not connected yet, and alerts are only printed on the server.

## The parts

```mermaid
flowchart TD
    phone["Android app<br/>screens only, no network code yet"]
    caddy["Caddy<br/>HTTPS, tested on localhost"]
    http["main.kt<br/>Ktor on 127.0.0.1:8080"]
    logic["Functies.kt and SignUp.kt<br/>the rules"]
    security["Security<br/>passwords, sessions, login limit"]
    repo["Repository<br/>all SQL"]
    pool["DatabaseConnection<br/>HikariCP, 5 connections"]
    db[("MySQL 8.4<br/>database 20h")]

    phone -. "planned" .-> caddy
    caddy --> http
    http --> logic
    http --> security
    logic --> security
    logic --> repo
    repo --> pool
    pool --> db
```

An arrow means "calls". The answer comes back the same way, so it isn't drawn. The dotted arrow is planned.

| Part | Where | Job |
| --- | --- | --- |
| Android app | `Front-end/`, branch `UI` | Jetpack Compose screens: login, main, map, family, settings |
| Caddy | On the server | Handles HTTPS and passes requests to port 8080 |
| HTTP layer | `main.kt`, `LocationRequest.kt` | Reads the request and token, returns a status code |
| Rules | `Functies.kt`, `SignUp.kt` | Decides what is allowed and what happens |
| Security | `Security/` | Hashing, password rules, sessions, login limit |
| Repositories | `Repository/` | The only place with SQL, one object per table |
| Connection pool | `Database/DatabaseConnection.kt` | The only place that knows how to reach MySQL |

Each layer only calls the ones below it. SQL never appears in `Functies.kt`, and a repository never decides who is logged in.

The server listens on `127.0.0.1`, so other devices can't reach it directly. They have to go through Caddy.

## The data

```mermaid
erDiagram
    accounts ||--o{ links : "supervises"
    accounts ||--o{ links : "is supervised"
    accounts ||--o{ locations : "sends"
    accounts ||--o{ invite_code : "creates"
    accounts {
        bigint id PK
        varchar email UK
        varchar password_hash
    }
    links {
        bigint supervisor_id PK
        bigint supervised_id PK
        bigint requested_by FK
        enum status
        tinyint can_see_location
        tinyint gets_alerts
        tinyint inactivity_threshold_hours
    }
    invite_code {
        bigint account_id FK
        varchar code_hash PK
        enum owner_role
        datatime expires_at
        
    }
    locations {
        bigint id PK
        bigint account_id FK
        decimal latitude
        decimal longitude
        datetime recorded_at
    }
```

### How to read this diagram

The symbols at the ends of a line show how many rows can belong together.

| Symbol | Where | Means |
| --- | --- | --- |
| Two short stripes | At `accounts` | Exactly one |
| Circle with a fork | At `links`, `locations` and `invite_code` | Zero or more |

The "sends" line reads: one account has zero or more locations, and each location belongs to exactly one account. `links` has two lines to `accounts`, because every link needs a supervisor and a supervised person.

| Letters | Means |
| --- | --- |
| PK | Primary key: identifies the row |
| FK | Foreign key: points to a row in another table |
| UK | Unique key: no two rows can have the same value |

In `links`, `supervisor_id` and `supervised_id` form one primary key together. A person can be in many links, but the same pair in the same roles can exist only once.

The diagram leaves out some columns to stay readable.

### What the tables mean

There is one kind of account. A row in `links` says that one person supervises one other person, and two people can supervise each other with two rows. [ADR 0001](adr/0001-links-between-accounts.md) explains why.

Deleting an account also deletes its links and locations. Locations older than 30 days are deleted by a daily MySQL event. The full table definitions are in `Back-end/src/main/resources/Database-blueprint/schema.sql`.

## What happens when a phone sends a location

1. The app sends `POST /locations` with its token in the `Authorization` header.
2. `main.kt` looks up the token in `SessionStore`. An unknown or expired token gets a 401.
3. `saveMyLocation` checks that the coordinates can exist. If they can't, the answer is 400.
4. `LocationRepository` saves the row. The account comes from the session and the time comes from the server, so the phone can't fake either one.
5. The answer is 201.

## How an alert is decided

`alertWhenNoActivityDetected` goes through every accepted supervisor of one person. For each supervisor with alerts on, it compares the time of the newest location with that supervisor's own limit, which is 20 hours by default. If no location was ever sent, the clock starts when the link was accepted.

"Activity" currently means that the server received a location. It does not check whether the phone moved.

## What is missing

| Gap | Effect |
| --- | --- |
| No login or sign-up endpoint | The app can't get a token, so it can't use `POST /locations` yet |
| Nothing starts the alert check | No timer calls `alertWhenNoActivityDetected`, and alerts only go to the console |
| Alerts can repeat | Nothing remembers that a supervisor was already warned |
| Sessions are kept in memory | Everyone is logged out when the server restarts (issue #52) |
| Movement is not checked | A phone lying still for 20 hours looks fine as long as it keeps sending |
| End-to-end encryption is planned, not built | The server needs readable coordinates today, so this changes the design |
| `FamilyTree` exists only in memory | It has no table and is not connected to links |
| Expired invite codes stay in the table | They don't work anymore, but nothing deletes them |
| Making a new invite code doesn't stop the old one | Both work until they expire or are used |
