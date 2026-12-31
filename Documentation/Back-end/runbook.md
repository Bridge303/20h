<!-- A runbook answers: how do I deploy, back up or fix it?
     Write it for someone who is stressed at 23:00: exact commands, what you should see, what to do if you don't.
     This repo is public. Never put IP addresses, passwords or server names in here. -->

# Runbook

20h does not run on a real server yet. The plan is a server at school with Caddy in front (issue #42); until then this runbook covers a development machine. Steps marked TODO have to be filled in once that server exists.

Most tasks show two ways: with commands in the terminal, or with buttons in IntelliJ and MySQL Workbench. Pick one; the result is the same.

## Start the server

1. Check that MySQL 8.4 is running.
2. Set `DB_URL`, `DB_USER` and `DB_PASSWORD`. The [README](../README.md) shows how.
3. Start it.

In the terminal, from the `Back-end` folder:

```powershell
.\gradlew run
```

Or in IntelliJ: pick the run configuration for `main.kt` at the top right and click the green arrow.

You should see `Database reachable: true`. Then open http://127.0.0.1:8080/hello in a browser, or run this in a second terminal:

```powershell
curl.exe http://127.0.0.1:8080/hello
```

The answer is `Helo World!`. This only proves that the web server works; the database check happens once, at the start.

Stop the server with Ctrl+C in the terminal, or with the red square in IntelliJ. Sessions are saved in the database, so everyone stays logged in.

## HTTPS on your own machine

This only works in the terminal. With the server running:

```powershell
caddy reverse-proxy --from localhost --to 127.0.0.1:8080
```

Open `https://localhost/hello`. A request over plain HTTP should be redirected with status 308.

## Set up the database

### In the terminal

Start in the root folder of the repo and use the `mysql` client. PowerShell changes the backticks around `` `20h` ``, so don't pass these commands on the command line.

```
mysql -u root -p
mysql> source Back-end/src/main/resources/Database-blueprint/schema.sql
mysql> SHOW TABLES FROM `20h`;
```

You should see `accounts`, `links`, `invite_code`, `password_resets`, `known_phones`, `sessions` and `locations`.

The daily cleanup of old locations needs the event scheduler:

```
mysql> SHOW VARIABLES LIKE 'event_scheduler';
mysql> SET PERSIST event_scheduler = ON;
mysql> SHOW EVENTS FROM `20h`;
```

### In MySQL Workbench

1. Open your connection as root.
2. Choose File > Open SQL Script and pick `schema.sql` from `Back-end/src/main/resources/Database-blueprint/`.
3. Click the lightning bolt to run the whole file.
4. Click the refresh icon next to Schemas on the left. `20h` should be there with `accounts`, `links`, `invite_code`, `password_resets`, `known_phones`, `sessions` and `locations`.
5. Open a new query tab and run the three event scheduler lines above, without `mysql>`.

### About the event scheduler

`SET PERSIST` survives a restart of MySQL. `SET GLOBAL`, which `schema.sql` mentions, does not.

### Change a table later

`schema.sql` uses `CREATE TABLE IF NOT EXISTS`, so running it again never changes a table that is already there. An existing database needs an `ALTER TABLE`. Make a backup first, run the change in the `mysql` client or a Workbench query tab, and update `schema.sql` in the same pull request so new databases match.

## Back up

### In the terminal

```powershell
mysqldump -u root -p --single-transaction --events --databases 20h --result-file=20h-backup.sql
```

`--events` matters: without it the cleanup event is missing from the backup. `--result-file` stops PowerShell from saving the file in the wrong encoding.

### In MySQL Workbench

1. Choose Server > Data Export.
2. Tick `20h` in the list of schemas.
3. Tick "Dump Events". It is off by default, and without it the cleanup event is missing.
4. Choose "Export to Self-Contained File" and pick where to save it.
5. Tick "Include Create Schema" and click Start Export.

If Workbench warns that its `mysqldump` version doesn't match the server, go to Edit > Preferences > Administration and point "Path to mysqldump Tool" to the one from MySQL 8.4.

### Where backups go

A backup holds real locations and password hashes. Never commit it, and delete backups after 30 days, otherwise old locations stay around after the database has removed them.

TODO: where backups are stored, how often they run, and who checks them.

## Restore

> Restoring replaces the tables in `20h` with the ones from the backup. Everything saved after the backup is lost.

1. Stop the 20h server.
2. Make a backup of the current state, even if it is broken.
3. Load the file.

In the terminal:

```
mysql -u root -p
mysql> source 20h-backup.sql
mysql> SELECT COUNT(*) FROM `20h`.accounts;
mysql> SHOW EVENTS FROM `20h`;
```

Or in MySQL Workbench: choose Server > Data Import, then "Import from Self-Contained File", pick the backup and click Start Import. Run the last two lines above in a query tab, without `mysql>`.

4. Check that the number of accounts looks right and that `ev_delete_old_locations` is listed.
5. Start the server again.

Practise this on a separate MySQL server before you need it. A backup nobody has restored might not work.

## Deploy a new version

TODO, once the school server exists. At least these steps are needed:

1. The GitHub Actions run is green, and the database tests passed on someone's machine. GitHub skips those tests because it has no database.
2. Back up the database.
3. Apply any `ALTER TABLE` from the pull request.
4. Replace the old build and start the server.
5. Check `/hello` over HTTPS and look for `Database reachable: true`.
6. If something is wrong, go back to the previous build.

## Fix common problems

| What you see | Cause | What to do |
| --- | --- | --- |
| `Environment variable DB_URL is not set` | The variable is missing in this terminal or run configuration | Set it in the terminal, or in IntelliJ under Run > Edit Configurations, and start again |
| The server stops at startup with a database error | MySQL is off, or the login is wrong | Start MySQL, then test the same user with the `mysql` client or "Test Connection" in Workbench |
| `REFERENCES command denied` | The MySQL user may not create foreign keys | Run `schema.sql` as root |
| Port 8080 is already in use | An older server is still running | Stop it with Ctrl+C or the red square, then start again |
| Every phone suddenly gets a 401 | The `sessions` table was emptied, or the server uses another database | Check `DB_URL`, then let users log in again |
| Someone can't log in and gets a 429 | 5 tries in 15 minutes | Wait 15 minutes |
| Times are 1 or 2 hours off | `DB_URL` has no UTC settings | Use the URL from the README |
| Locations older than 30 days are still there | The event scheduler is off | See "Set up the database" |
