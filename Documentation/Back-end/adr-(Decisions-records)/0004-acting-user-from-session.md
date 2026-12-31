# 0004. Take the acting person from the session, not from the request

Status: Accepted
Date: December 2026

## Context

Many actions depend on who is asking: accepting a link, turning on location sharing, saving a location. The simple way is to let the app send its own account ID with each request.

Anyone can change a request before it is sent. With that approach, a stranger could send grandma's ID and turn on location sharing for himself.

## Decision

After login the app gets a random token. The server looks the token up and finds the account that belongs to it. Functions that act for someone take a `Session` and never a separate "my ID" value.

## Options

| Option | For | Against |
| --- | --- | --- |
| Token looked up on the server | Can't be faked by changing an ID; the server can end a session at any time | The server has to remember sessions |
| Account ID in the request | Very little code | Anyone can act as anyone else |

## Consequences

Only `SessionStore` can create a `Session`, so code elsewhere can't invent one.

Changing a password ends every session of that account, which logs out a stolen phone.

Sessions are saved in the `sessions` table, so they survive a restart. The table holds only a hash of each token, so a stolen copy of the database can't be used to log in.

Functions without a `Session`, such as `checkLatestLocation` and `alertWhenNoActivityDetected`, are for the server's own use. An endpoint must never pass an ID from a request into them as the person asking.
