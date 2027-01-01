<!-- A changelog answers: what changed per version?
     Write for people who use the project, not a copy of the commit list. Newest version on top.
     At a release, rename "Unreleased" to the version and date, for example "0.1.0 (2027-02-01)", and start a new "Unreleased". -->

# Changelog

20h has no releases yet, so everything is under Unreleased. This covers the `Back-end` branch up to 29 December 2026.

## Unreleased

### Added

- Phones can send their location with `POST /locations`. Impossible coordinates are refused.
- `GET /hello` to check that the server runs.
- Sign-up, with checks on name, email, phone number and password.
- Login with a token that is valid for 30 days.
- Password change, which logs out every device.
- Links between accounts: request with an invite code, accept, remove, and see waiting requests.
- Location sharing per link. It is off until the supervised person turns it on.
- An inactivity limit per supervisor, from 1 to 72 hours, with 20 as the default.
- A check that finds which supervisors need an alert. It only prints the alert for now.
- MySQL storage for accounts, links and locations.
- Automatic deletion of locations older than 30 days.
- Tests on every push through GitHub Actions.
- Invite codes to connect two accounts. A code works once and expires after 15 minutes.
- Link requests need an invite code, so nobody can find accounts or send requests by trying account IDs.
- `requestLink`, which took account IDs.
- Sessions are saved in the database, so users stay logged in when the server restarts. Expired sessions are deleted every day.

### Changed

- There is one type of account. Child and parent accounts are gone, and links say who supervises whom.
- The database is called `20h` (it was `twentyh`).
- Time columns use `DATETIME` in UTC.
- A phone number is required.
- Making a new invite code stops your older ones. After an automatic refresh they work for up to 10 more seconds.

### Removed

- `ChildData`, `ParentData` and `UserRole`.
- The tables `families` and `family_parents`, and the column `is_child`.
- The fake test locations.

### Security

- Passwords are stored as salted PBKDF2 hashes.
- Passwords need at least 12 characters, and common or repeated ones are refused.
- Login and password change stop after 5 tries in 15 minutes.
- Login takes as long for an unknown email as for a wrong password, so timing doesn't show who has an account.
- Every action on an account takes the person from the login token.
