# Emergency Response System

A four-role classroom simulation designed for Dhaka Metro, Mirpur, and Savar. The system uses JavaFX and MariaDB. All priority rules and route times are fictional. The application cannot contact real emergency services.

## Run on Windows

Use JDK 25 and open PowerShell in the project root directory. Run `.\mvnw.cmd javafx:run` to start the application or `.\mvnw.cmd package` to run tests and build the JAR file. The first build may require an internet connection to download dependencies. The VS Code launch configuration still uses `com.emergency.Main`.

The default embedded database is stored under `data/mariadb`. Run only one instance at a time and close ERS normally before restarting. Tests use separate databases under `target`. For existing external installations, refer to [the database settings](backend/resources/config/db.properties.example).

## Sample Accounts

All 18 interactive demo accounts share the password `bubt1234`. This password is intended for classroom demonstrations only.

| Role | Email |
|---|---|
| Administrator | `shaharia@gmail.com` |
| Public user | `inteshar@gmail.com` and `user1@gmail.com` through `user5@gmail.com` |
| Call operator | `biplob@gmail.com` and `operator1@gmail.com` through `operator5@gmail.com` |
| Ambulance personnel | `ambulance1@gmail.com` through `ambulance5@gmail.com` |

On the first launch, five vehicles are assigned missions while two requests remain in the waiting queue. Each crew number corresponds to its vehicle number. Complete a mission to see the scheduler automatically assign the next waiting case. Inteshar and User 5 initially have no active requests.

## Existing Installations

During startup, the scheduler processes waiting cases while preserving existing assignments. Previous dispatcher accounts are excluded from login and user management. Historical foreign keys remain valid. A disabled system account records new automatic assignments. No manual migration is required for the previous ERS schema.

The current [viva guide](docs/viva-guide.md) explains the system workflow and source files. Older reports, screenshots, and specifications in `docs` describe the previous five-role version.
