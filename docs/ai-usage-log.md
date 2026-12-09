# AI Usage Log

Required deliverable (section 8, item 20). Record at a high level what AI helped with, and how *you*
reviewed and validated it. Never paste secrets, tokens or real personal data into prompts.

| Date | Task | What AI did | My review / validation | Changes I made |
|------|------|-------------|------------------------|----------------|
| 2026-12-08 | Week 0 planning | Claude drafted the planning pack (plan, mindset, prerequisites, folder structure, first-draft diagrams, rules checklist) from the assignment document | _To fill in: read each file, checked plan against section 7 and deliverables against section 8_ | _To fill in_ |
| 2026-12-08 | Plan update | Claude compressed the plan to a 14-day sprint, recorded my answers, and wrote the currency/Keycloak decision note | _To fill in_ | _To fill in_ |
| 2026-12-09 | Day 2 design review | Claude reviewed the whole design pack against the assignment document section by section, fixed a package-name contradiction in `04-folder-structure.md`, added the missing `reconciliation_result` entity to the ERD, and — at my request — merged `processed_event` into `audit_log` (added nullable `event_id`/`consumer` columns plus a partial unique index) across 7 docs files | _To fill in_ | _To fill in_ |
| 2026-12-09 | Day 3: project foundation + customer/KYC slice | Claude generated the Spring Boot 4.1.3 Maven project (via the real Spring Initializr, fetched in a browser pane since this environment can't reach start.spring.io directly), wrote `docker-compose.yml` (Postgres/Kafka-KRaft/Redis/Keycloak), all 12 Flyway migrations + a local-only seed data migration, the global error handler, the correlation-id filter, springdoc OpenAPI config, and the full customer module (entity/repo/service/controller/DTOs) including a KYC-simulation endpoint not in the original 8-endpoint contract (added and documented in `api-contract.md` as "1a"), plus unit tests (`CustomerServiceTest`) and web-layer tests (`CustomerControllerTest`) | _To fill in: read every file, ran `docker compose up -d`, `mvn test`, and the two curl examples in the README | _To fill in_ |
