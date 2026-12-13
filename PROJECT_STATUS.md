# Shipping Manager project status

**Version** `0.1.0-SNAPSHOT` · **Phase 1 — Project Foundation** complete · **Target** `1.0.0`

The next phase is **Phase 2 — Domain Model**. It awaits explicit authorization.
No implementation increment is currently authorized. Once approved, begin with
[2.1, shipping methods and zones](ROADMAP.md).

## Repository and increments

[Shipping Manager](https://github.com/yurijserrano/shipping-manager) is private.
The default branch is `main`, tracking `origin/main` over HTTPS. GitHub attributed the
foundation commit to Yuri Serrano (`yurijserrano`).

| Phase 1 work | Evidence |
|---|---|
| 1.1–1.6, environment, repository, build and startup | `dd2b7c6` 🎉 chore: initialize Spring Boot project. Pushed and verified against origin/main. |
| 1.7, project continuity | 📝 docs: define MVP and development roadmap. This commit records the approved scope, process, roadmap and checkpoint. |

Verify the latest commit and synchronization using [the recovery procedure](METHODOLOGY.md).
The [MVP](docs/MVP.md) describes the release target. The current JAR starts the Spring
context and exits normally. There is no HTTP listener, database or business logic yet.

## Foundation decisions

- Manual Maven setup with `br.com.yuriserrano:shipping-manager`, Java 21 and
  `br.com.yuriserrano.shippingmanager.ShippingManagerApplication`. The Spring Boot
  parent manages versions. Only the core and test starters are direct dependencies.
- Spring Boot 4.2.0 supports the installed JDK and Maven according to the
  [system requirements](https://docs.spring.io/spring-boot/system-requirements.html).
  The [Springdoc compatibility matrix](https://springdoc.org/) (FAQ 13.82)
  includes 3.2.1 for Boot 4.2.x. Its [published POM](https://repo.maven.apache.org/maven2/org/springdoc/springdoc-openapi/3.2.1/springdoc-openapi-3.2.1.pom)
  uses Boot 4.2.0. Recheck the exact version and integration in Phase 8.
- Maven Wrapper 3.3.4 uses scripts only and pins Maven 3.9.16 with a ZIP SHA-256.
  The distribution matched Maven Central's SHA-512. Git preserves LF and executable
  mode for `mvnw` and CRLF for `mvnw.cmd`. Unix environments need `unzip` for the
  pinned ZIP and a SHA-256 utility. Validation ran on Windows.
- Ignore local runtime and IDE files, credentials and generated outputs. Limit the
  data and logs directory rules to the root to keep Java packages visible.

## Validation

Windows 11, Temurin JDK 21.0.2+13, Maven 3.9.16, Git 2.56.1.windows.2 and GitHub CLI 2.106.1.

| Check | Observed result |
|---|---|
| `.\mvnw.cmd -v` | Maven 3.9.16 running on Java 21.0.2 |
| `.\mvnw.cmd -B -ntp clean verify` | Build succeeded. One test passed with zero failures, errors or skips. Java 21 bytecode and executable JAR produced. |
| `ShippingManagerApplicationTests` | Invoked the main method, verified an active context and exactly one application bean. |
| `.\mvnw.cmd -B -ntp dependency:tree` | Stable external versions including Spring Framework 7.1.0 and JUnit Jupiter 6.1.3. |
| `java -jar target/shipping-manager-0.1.0-SNAPSHOT.jar` | Successful startup and normal exit. |
| Documentation review | Checked the four continuity files, internal links, 21 requirements, nine endpoints, business tables, REST criteria and full roadmap against the approved scope. |

## Limitations and blockers

No outstanding Phase 1 blocker. Mockito's test integration triggered a dynamic Java
agent warning on JDK 21. The tests passed without suppressing warnings. Revisit agent
configuration before moving to a JDK that restricts dynamic attachment.

Future modules were checked for availability only. Validate each integration in its
assigned phase. CI, the release README and the license file are pending their scheduled
phases. This is a local educational project with no production readiness claim.
