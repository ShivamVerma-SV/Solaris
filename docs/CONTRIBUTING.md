# Review 2 contribution workflow

Assign these work packages to the teammates who will implement, verify or review the changes. A contribution should describe the work each person actually performed.

| Work package | Files and areas | Evidence to include |
| --- | --- | --- |
| Java API and security | Request validation, authentication, JWT and ownership checks | A focused change or review with the relevant JUnit results and expected HTTP responses |
| Telemetry and analytics | JDBC day grouping, energy/storage queries and alert evaluation | Boundary cases, expected kWh totals and results from a disposable PostgreSQL database |
| Angular and usability | Admin overview, homeowner comparison, trend filters and guards | Angular test results, browser checks at desktop and mobile widths, and screenshots |
| Integration and submission | Compose checks, README, viva and presentation | Verification commands with results, documentation corrections and a rehearsed demo |

1. Agree on ownership with your teammates and create a branch from the team's agreed base. Assign a reviewer from another work package.
2. Review your diff and stage only the files or hunks you actually worked on. Use small, descriptive commits under your own GitHub account.
3. Open a pull request when your change is ready. State the behavior changed, the commands you ran, the results and any known limitations.
4. Review the pull request on GitHub. Record concrete feedback or test evidence and resolve review threads before merging.
5. Use the final pull requests, review comments and test results as teamwork evidence. If one teammate tests or reviews a shared draft, describe that contribution directly in the PR.

Keep local environment files, credentials, automated output and the PowerPoint in their ignored locations. Dashboard screenshots in `docs/screenshots/` should contain only disposable demonstration data.
