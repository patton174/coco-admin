# Coco Admin Agent Guide

## Product Positioning

Coco Admin is an open-source ERP product built on Coco Framework. It starts as
a modular monolith so domain boundaries, transactions, operations, and API
contracts remain explicit while deployment stays simple.

This repository owns all ERP behavior, including business models, database
migrations, transaction boundaries, application services, and public APIs.
Coco Framework provides reusable Web infrastructure only. ERP concepts and
product-specific behavior must never be pushed back into Coco Framework.

`coco-generate` may be used during development to create readable source code.
Generated source copied into this repository becomes Coco Admin source: it must
be reviewed, tested, maintained, and evolved here without a runtime dependency
on the generator.

## Architecture Rules

- Prefer one Spring Boot application with explicit package-level module
  boundaries over premature distributed services.
- Keep system management, organization and authorization, master data,
  procurement, sales, inventory, and finance as distinct business modules.
- A module owns its domain model and persistence. Cross-module work goes through
  application services or explicit domain events, not direct table access.
- Keep transaction boundaries in Coco Admin application services. Do not hide
  business transactions in framework extensions, generated runtime controllers,
  or annotations with opaque behavior.
- Do not claim an ERP capability exists until its model, API, persistence,
  authorization, tests, and operational behavior are implemented.
- The current foundation intentionally has no database-backed ERP module.
  MyBatis-Plus, tenant, data-permission, and codegen features remain disabled
  until a product phase requires them.
- If `.codegraph/` exists, use CodeGraph before broad source searches. After
  source changes, run `codegraph sync .` before follow-up exploration.

## Development Environment

- Use JDK 21 for development and CI.
- Compile application bytecode for Java 17 through the Coco parent build.
- Use Maven and the repository `pom.xml`; do not introduce a second build tool.

Verification on PowerShell:

```powershell
$env:JAVA_HOME='D:\Programs\Java\jdk_21'
$env:Path="$env:JAVA_HOME\bin;$env:Path"
mvn -B -ntp verify
```

Focused startup check:

```powershell
mvn -B -ntp spring-boot:run
```

## Pull Request Workflow

- Work on a focused branch and merge through a pull request into `main`.
- Do not push directly to protected `main` and do not use force pushes.
- Keep each pull request within one product or infrastructure concern.
- Require `CI gate` to pass and resolve review conversations before merge.
- Use merge commits so product phase boundaries remain visible in history.
- Do not commit generated build output, local secrets, IDE metadata, or
  CodeGraph database files.
