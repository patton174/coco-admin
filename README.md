# Coco Admin

English | [简体中文](README_CN.md)

Coco Admin is an open-source ERP product foundation built on
[Coco Framework](https://github.com/patton174/coco-framework). The repository
currently provides a runnable Spring Boot baseline and a system status API. It
does not yet claim completed procurement, sales, inventory, finance, master
data, organization, or authorization functionality.

## Current Scope

- Single-module, modular-monolith-first Spring Boot application.
- JDK 21 development toolchain with Java 17 target bytecode.
- Coco Framework parent and starter at version `2.0.1`.
- `GET /api/admin/system/status` for explicit foundation status.
- Database-oriented Coco features disabled until a product module owns a real
  model, migration, transaction, and API.
- The standalone `framework-acceptance/` test fixture project covers published
  Framework Web and data-feature integration paths during root `mvn verify`.
  It is isolated test infrastructure, not ERP models, modules, APIs, or
  production database initialization; root `mvn test` retains the production
  FOUNDATION feature plan.

The staged product boundaries are defined in
[the product boundary specification](docs/specs/2026-07-11-coco-admin-product-boundary.md).

## Related Projects

- [Coco Framework](https://github.com/patton174/coco-framework) provides the
  reusable Web server infrastructure.
- [coco-generate](https://github.com/patton174/coco-generate) may generate
  development-time source scaffolding. Generated source becomes owned and
  maintained by Coco Admin after it enters this repository.

Neither project owns ERP domain behavior. Business models, transactions, APIs,
and migrations remain in Coco Admin.

## Run

Prerequisites: JDK 21 and Maven.

```bash
mvn -B -ntp verify
mvn -B -ntp spring-boot:run
```

Then request:

```bash
curl http://localhost:8080/api/admin/system/status
```

The application payload reports:

```json
{
  "product": "Coco Admin",
  "status": "FOUNDATION",
  "version": "0.1.0-SNAPSHOT"
}
```

Coco Framework may wrap this payload in its standard HTTP response envelope.

## License

Licensed under the [Apache License 2.0](LICENSE).
