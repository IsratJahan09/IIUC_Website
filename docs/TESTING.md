# Testing report

## Automated tests in the project (`mvn clean verify`)

| Test | Covers |
|---|---|
| `AuthenticationFlowIntegrationTest` | registration, approval, student IDs, login per status, remember-me, logout, deactivation, role access, setup |
| `RecoveryFlowIntegrationTest` | email verification link (single use, only hash stored), unverified login blocked, OTP reset end to end (code never in the page, single use), same answer for unknown email, lockout after 5 wrong passwords + admin unlock |
| `SemesterFlowIntegrationTest` | admin semester/section/teacher set-up, student registration, teacher post → only enrolled students notified and can see it, 404 for other students and teachers, marks → submit → publish → student grade, out-of-range marks refused, invoice → reported payment does not change balance → duplicate transaction refused → staff verification → PAID + receipt, every portal page renders for its role |
| `UserAccountServiceTest` | approval rules, last admin protection, lockout counter, role change rules |
| `PasswordResetServiceTest` | OTP stored hashed, 5-minute expiry, generic handling of unknown emails, per-IP rate limit, single use, wrong-attempt limit |
| `GradeCalculatorTest` | totals, UGC boundaries, component ranges, credit-weighted GPA |
| `ScheduleOverlapTest` | class time clash rules, Saturday-first week |
| `FileStorageServiceTest` | random names, content signature check, type/size limits, path traversal |
| `DemoPasswordRuleTest`, `StudentIdGeneratorTest`, `HomeContentServiceTest`, `StatusServiceTest`, `PublicPagesIntegrationTest` | supporting rules and public pages |

Integration tests use H2 in MySQL mode with the real Flyway migrations, the real security filter chain and MockMvc.

## What was checked while writing this version

The environment used to write this version could not download dependencies from Maven Central, so
`mvn verify` could **not** be run there. Instead:

1. All main Java sources (except `SecurityConfig`) were compiled with `javac` against hand-written API
   stubs of Spring, Jakarta, Hibernate, POI and Thymeleaf: **0 errors**.
2. The new test classes were compiled against the main classes plus stubs of JUnit/Mockito/AssertJ/MockMvc: **0 errors**.
   All test sources pass a Java syntax check.
3. Scripts checked that: every `@{...}` link and form action in the templates matches a controller route
   (no dead links), every view returned by a controller exists, every fragment reference exists, tags are
   balanced, expression braces/quotes are balanced, template property names exist in the model classes,
   every entity column exists in the Flyway schema (Hibernate `validate`), and every Spring Data
   derived query and JPQL path resolves to real entity properties.
4. No inline scripts or styles in web pages (strict CSP).

These checks are not a substitute for running the application: they cannot catch runtime behaviour,
SQL that H2/MySQL rejects, or Thymeleaf evaluation errors. **Run `mvn clean verify` and the manual flow in
`USER_GUIDE.md` before using the system.**

## Manual test checklist

Follow "Try the whole flow" in `USER_GUIDE.md`, then on a phone-sized window (Chrome DevTools, 375 px)
open each portal page and check that menus, tables (scroll sideways) and forms are usable.
