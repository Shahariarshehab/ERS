# Emergency Response System

A four-role classroom simulation for Dhaka Metro, Mirpur and Savar. It runs on JavaFX and MariaDB. The priority rules and route times are fictional. The program cannot contact emergency services.

## Run on Windows

Use JDK 25. Open PowerShell in the project root. Run `.\mvnw.cmd javafx:run` to start, or `.\mvnw.cmd package` to run the tests and build the JAR. The first build may need internet access to download dependencies. The VS Code launch entry still uses `com.emergency.Main`.

The default embedded database persists under `data/mariadb`. Open one instance at a time. Close ERS normally before restarting. Tests use separate databases under `target`. For existing external installations see [the database settings](backend/resources/config/db.properties.example).

## Sample accounts

All 18 interactive demo accounts use `bubt1234`. Use this password only for the classroom demo.

| Role | Email |
|---|---|
| Administrator | `shaharia@gmail.com` |
| Public user | `inteshar@gmail.com` and `user1@gmail.com` through `user5@gmail.com` |
| Call operator | `biplob@gmail.com` and `operator1@gmail.com` through `operator5@gmail.com` |
| Ambulance personnel | `ambulance1@gmail.com` through `ambulance5@gmail.com` |

On first launch, five vehicles receive missions and two requests wait. The crew number matches the vehicle number. Complete a mission to see the scheduler assign the next waiting case. Inteshar and User 5 start without active requests.

## Existing installations

On startup the scheduler processes waiting cases. It preserves existing assignments. The old dispatcher accounts are excluded from login and user management. Historical foreign keys remain valid. A disabled system account records new automatic assignments. No manual migration is needed for the previous ERS schema.

The current [viva guide](docs/viva-guide.md) explains the workflow and source files. Older reports, screenshots and specifications in `docs` describe the earlier five-role version.
