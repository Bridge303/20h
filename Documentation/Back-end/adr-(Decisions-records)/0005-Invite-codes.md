<!-- Copy this file to NNNN-short-name.md and use the next number.
     Never rewrite an accepted record. If you change your mind, write a new one and set the old status to "Replaced by NNNN". -->

# 0005. Invite-codes

Status: Accepted by Toucan
Date: 2026-12-31

## Context

`requestLink` took two account IDs, and those count up from 1. Any logged-in user could try every number. An ID that existed got a request, and one that didn't gave an error.

A stranger could use this to count our accounts and to send requests to people he doesn't know, like grandma.

## Decision

Someone who wants to connect makes an invite code and chooses their own role in the link: supervisor or supervised. The other person enters the code, which sends a request to the person who made it. The link only works after that person accepts.

A code works once and expires after 15 minutes.

## Options

| Option | For | Against |
| --- | --- | --- |
| Invite codes | Can't be guessed, expire and work once | A new table and a lot of new code; users have to share a code first |
| Account IDs that count up | Very little code | Anyone can guess them and send requests to strangers |
| Random account IDs | Can't be guessed | They never expire, so anyone who has one can keep sending requests |

## Consequences

Users have an extra step: they have to get the code to the other person within 15 minutes. That is harder when they live far apart. In return, strangers can't find accounts or send requests by trying IDs.

The database only stores a SHA-256 hash of the code. The person who enters a code gives no name or email, so the server has to find the row by its hash. `PasswordHasher` gives a different hash every time, so it can't be used here. SHA-256 is safe for this because the codes are long, random and short-lived.

Account IDs can keep counting up, because `useInviteCode` never takes one from the app.


