<!-- A README answers: what is this and how do I run it?
     A new teammate should get from here to a running program without asking anyone. Put details in the other documents. -->

# 20h

20h warns you when someone you care about might need help. The phone of, say, your grandma sends its location to a server. If nothing arrives for 20 hours, the people who look after her get an alert.

It is being built by a student team and is not ready for real use. For the moment the server can save locations and work out who needs an alert, but alerts only show up as a line of text in the terminal where the server is running. The Android app will run on the user's phone and only send and receive data through the server. That connection isn't fully built yet.

## What is in the repo

| Folder | Contents |
| --- | --- |
| `Back-end/` | Kotlin server (Ktor) and the MySQL database schema |
| `Front-end/` | Android app in Jetpack Compose, on the `UI` branch |
| `../../../Downloads/Documentation` | How it works and why |

The newest server code is on the `Back-end` branch; `main` is behind.

## Run the back-end

You need JDK 21, MySQL 8.4 and Git. The commands are for Windows PowerShell. On Linux or macOS, use `./gradlew` and `export NAME="value"`.

1. Get the code:

```powershell
git clone https://github.com/Bridge303/20h
cd 20h
git switch Back-end
```

2. Create the database from the `mysql` client:

```
mysql -u root -p
mysql> source Back-end/src/main/resources/Database-blueprint/schema.sql
```

3. Tell the server how to reach it. Use your own MySQL user and password, and never commit them.

In the terminal (this lasts until you close it):
Or use System Environment Variables

```powershell
$env:DB_URL = "jdbc:mysql://localhost:3306/20h?connectionTimeZone=UTC&forceConnectionTimeZoneToSession=true"
$env:DB_USER = "your-user"
$env:DB_PASSWORD = "your-password"
```

Or in IntelliJ (this stays saved): go to Run > Edit Configurations, pick the configuration for `main.kt`, and paste this into "Environment variables":

```
DB_URL=jdbc:mysql://localhost:3306/20h?connectionTimeZone=UTC&forceConnectionTimeZoneToSession=true;DB_USER=your-user;DB_PASSWORD=your-password
```

The tests have their own run configuration, so add the same line there.


4. Start the server:

```powershell
cd Back-end
.\gradlew run
```

You should see `Database reachable: true`. Open http://127.0.0.1:8080/hello and you get `Helo World!`.

These four steps use the terminal. If you prefer a visual approach, you can do the same in GitHub Desktop or GitKraken (step 1), MySQL Workbench (step 2) and IntelliJ (steps 3 and 4).

## Run the tests

From the `Back-end` folder, in the same terminal:

```powershell
.\gradlew test
```

Without `DB_URL`, every test that needs MySQL is skipped and the run still looks green.

## More documentation

| Document | Read it when |
| --- | --- |
| [Architecture](Documentation/Back-end/architecture.md) | You want to know how the parts fit together |
| [API reference](Documentation/Back-end/api.md) | You call the server from the app |
| [Decision records](Documentation/Back-end/adr-(Decisions-records)) | You wonder why something was done this way |
| [Runbook](Documentation/Back-end/runbook.md) | You run, back up or repair the server |
| [Contributing](CONTRIBUTING.md) | You want to change something |
| [Changelog](CHANGELOG.md) | You want to see what changed |

## Licence

All Rights Reserved, see [LICENSE](LICENSE).
