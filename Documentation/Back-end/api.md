<!-- An API reference answers: what can I call, and what comes back?
     Give every call the same layout: input, answer, errors. Explain the "why" somewhere else. -->

# API reference

The server has two HTTP endpoints. The other features exist as Kotlin functions that still need an endpoint; they are listed below so the front-end knows what is coming.

Base URL during development: `http://127.0.0.1:8080`

## What the status codes mean

Every answer from the server has a three-digit code. The first digit gives the main message: 2 means it worked, 4 means something is wrong with the request, and 5 means something broke on the server.

| Code | Name | When 20h uses it |
| --- | --- | --- |
| 200 | OK | It worked |
| 201 | Created | It worked and something new was saved, such as a location or an account |
| 400 | Bad Request | A value is missing, impossible or not allowed |
| 401 | Unauthorized | We don't know who you are: no valid token, or a wrong email or password |
| 403 | Forbidden | We know who you are, but you may not do this |
| 404 | Not Found | The thing you asked for doesn't exist |
| 409 | Conflict | It clashes with something that is already there, such as an email in use |
| 429 | Too Many Requests | Too many tries; wait 15 minutes |
| 500 | Internal Server Error | The server hit an error it didn't expect, such as MySQL being off |

Our own code sends 200, 201, 400 and 401 today. Ktor adds a few by itself, such as 404 for a URL that doesn't exist, 415 when the `Content-Type` is wrong, and 500 for an unexpected error. 403, 409 and 429 belong to functions that still need an endpoint.

## HTTP endpoints

### GET /hello

Checks that the web server is running. It needs no token and does not check the database.

| Status | Body |
| --- | --- |
| 200 | `Helo World!` |

### POST /locations

Saves the current location of the logged-in person.

Headers:

| Header | Value |
| --- | --- |
| `Authorization` | `Bearer <token>` |
| `Content-Type` | `application/json` |

Body:

| Field | Type | Required | Allowed values |
| --- | --- | --- | --- |
| `latitude` | number | yes | -90 to 90 |
| `longitude` | number | yes | -180 to 180 |
| `errorRadius` | whole number, metres | no | 0 to 65535 |

Example:

```json
{
  "latitude": 50.8,
  "longitude": 4.4,
  "errorRadius": 20
}
```

| Status | Meaning |
| --- | --- |
| 201 | Saved |
| 400 | A value is missing or impossible, or the body is not valid JSON |
| 401 | The token is missing, unknown or expired |

All three answers have no useful body, so check the status code. Don't send a time or an account ID: the server sets the time in UTC and takes the account from the token.

There is no login endpoint yet, so a token can only be made inside the server, as the tests do.

## Functions that still need an endpoint

They are in `Functies.kt` and `SignUp.kt`. A `Session` comes from `SessionStore.findSession(token)`, which returns null when the caller should get a 401.

### Accounts

| Function | Returns |
| --- | --- |
| `signUp(name, email, phone, password)` | `UserSignUpResult` |
| `login(user_given_email, user_given_password)` | `UserLoginResult`, with a token on success |
| `changePassword(currentPassword, newPassword, session)` | `PasswordChangeResult`; logs out every device on success |

Each result already carries a message and an HTTP status:

| Function | Result | Status |
| --- | --- | --- |
| `signUp` | `USER_SIGNUP_SUCCES` | 201 |
| `signUp` | `INVALID_NAME`, `INVALID_EMAIL`, `INVALID_PHONE`, `WEAK_PASSWORD` | 400 |
| `signUp` | `EMAIL_ALREADY_TAKEN` | 409 |
| `login` | `USER_LOGIN_SUCCES` | 200 |
| `login` | `INVALID_CREDENTIALS`, for a wrong password and for an unknown email | 401 |
| `login` | `TOO_MANY_TRIES` | 429 |
| `changePassword` | `PASSWORD_CHANGED` | 200 |
| `changePassword` | `WEAK_PASSWORD` | 400 |
| `changePassword` | `WRONG_PASSWORD` | 403 |
| `changePassword` | `ACCOUNT_NOT_FOUND` | 404 |
| `changePassword` | `TOO_MANY_TRIES` | 429 |

Login and password change each allow 5 tries per 15 minutes. A password needs 12 to 128 characters and can't be a common one. Tokens are valid for 30 days.

### Links

| Function | Who may call it | Returns |
| --- | --- | --- |
| `createInviteCode(ownerRole, session, automaticRefresh = false)` | Anyone logged in | the plain code, valid for 15 minutes. Only its hash is saved. Your older codes stop right away, or within 10 seconds if `automaticRefresh` is true |
| `useInviteCode(typed_code, session)` | Anyone logged in, except the person who made the code | an `InviteCodeResult`, see below |
| `acceptLink(supervisorId, supervisedId, session)` | The person who did not send the request | true if a request was accepted |
| `removeLink(supervisorId, supervisedId, session)` | Either of the two people | true if a link or request was removed |
| `myPendingRequests(session)` | Anyone logged in | requests waiting for your answer |
| `setMyLocationSharing(supervisorId, enabled, session)` | The supervised person | true if an accepted link was changed |
| `setMyInactivityThreshold(supervisedId, hours, session)` | The supervisor, 1 to 72 hours | true if an accepted link was changed |

`removeLink` is also how you decline a request or take one back.

| Result of `useInviteCode` | Meaning | Status |
| --- | --- | --- |
| `REQUEST_SENT` | The request is waiting for the owner of the code | 200 |
| `WRONG_CODE` | Wrong, expired or already used | 400 |
| `OWN_CODE` | You made this code yourself | 400 |
| `ALREADY_LINKED` | There is already a link or an open request | 409 |
| `TOO_MANY_TRIES` | More than 5 tries in 15 minutes | 429 |

`ownerRole` is what the person who makes the code will be in the link: `supervisor` or `supervised`.

TO-DO: These calls throw an exception that a future endpoint has to turn into a status code:

| Situation | Exception |
| --- | --- |
| Supervising yourself, acting on someone else's link, hours outside 1 to 72 | `IllegalArgumentException` |
| Requesting a link that already exists, or with an unknown account | `SQLIntegrityConstraintViolationException` |

### Locations and alerts

| Function | Returns |
| --- | --- |
| `latestLocationOf(supervisedId, session)` | The newest `LocationRow`, or null |
| `checkActivity(accountId, thresholdHours)` | `FINE`, `INACTIVE` or `NEVER_SENT` |
| `alertWhenNoActivityDetected(accountId)` | IDs of the supervisors who got an alert |

`latestLocationOf` returns null both when you may not see the location and when there is none. A new link starts with location sharing off; only the supervised person can turn it on.

`checkActivity` and `alertWhenNoActivityDetected` take no session and check no rights. They are meant for the server itself and should not become endpoints as they are.
