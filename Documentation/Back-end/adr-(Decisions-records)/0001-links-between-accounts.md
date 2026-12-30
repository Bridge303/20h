<!-- A decision record answers: why did we choose X over Y? One choice per file. -->

# 0001. Use links between accounts, not child and parent accounts

Status: Accepted
Date: December 2026

## Context

The first design had two fixed account types. A child account was supervised, and parent accounts did the supervising inside one family.

That broke on ordinary situations:

- A mother supervises grandma, and her own son supervises her.
- Two parents want to supervise each other.
- Someone outside the family supervises one person, without the rest of the family seeing it.

In each case one person needs both roles, or the family group shows too much.

## Decision

There is one account type. A row in the `links` table says that a supervisor watches over a supervised person. The other person has to accept before the link does anything.

## Options

| Option | For | Against |
| --- | --- | --- |
| Links between accounts | Handles all three situations; settings per supervisor | Schema and classes had to be rewritten |
| Child and parent accounts | Already built; easy to explain | One person can't be both |

## Consequences

Location sharing, alerts and the inactivity limit are now set per link, so two supervisors of the same person can have different limits.

Two people who supervise each other have two rows, and each row is requested and accepted separately.

Access only ever comes from a link. If families return as a group, being in the same family must not give access to a location.

The removed parts are `UserRole`, `ChildData`, `ParentData`, `is_child`, and the tables `families` and `family_parents`. `FamilyTree` is still in the code but does nothing for supervision.
