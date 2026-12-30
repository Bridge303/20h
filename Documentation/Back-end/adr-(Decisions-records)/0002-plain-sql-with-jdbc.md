# 0002. Use plain SQL with JDBC, not the Exposed library

Status: Accepted
Date: December 2026

## Context

The Kotlin server has to read and write MySQL. We can write the SQL ourselves, or use a library such as Exposed that builds it from Kotlin code.

We are students, and learning SQL is one of the goals of the project.

## Decision

We write SQL by hand and run it through JDBC. HikariCP keeps a pool of open connections.

## Options

| Option | For | Against |
| --- | --- | --- |
| JDBC with plain SQL | We learn SQL; the query you read is the query that runs | More code per table; a typo in a column name only shows up when it runs |
| Exposed | Less repeated code; the compiler catches more mistakes | Another library to learn, and it hides the SQL we want to learn |

## Consequences

Each table gets a repository object with all of its SQL, and a row class such as `AccountRow`. Turning a result into a row is written by hand.

Because the compiler can't check SQL, every repository function needs a test that runs against a real MySQL database.

Every value goes in through a `?`. Pasting text into a query would open the door to SQL injection.
