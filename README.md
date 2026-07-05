# PayFlow

Учебный fintech backend — цифровой кошелёк на Spring Boot. Симулированные деньги, реальные проблемы: атомарность, идемпотентность, конкурентность.

**Статус: все 7 этапов ТЗ пройдены**, включая опциональный Этап 7 (Flyway, HikariCP, дневной лимит, Spring Security). 13 мин из каталога закрыты, каждая — с живой демонстрацией до и после фикса (см. ниже).

## Стек

| Область | Выбор |
|---|---|
| Язык | Java 17 |
| Фреймворк | Spring Boot 3.5.0 |
| Зависимости | Spring Web, Spring Data JPA, Validation, PostgreSQL Driver, Flyway, Spring Security |
| База данных | PostgreSQL 16, локальная установка (без Docker), порт **5000**, схема — только через Flyway-миграции |
| Сборка | Maven |
| Тесты | JUnit 5 + `@SpringBootTest` против реального `payflow_dev` (Testcontainers недоступен — нет Docker) |

## Запуск

```bash
mvn spring-boot:run
```

Профиль `dev` активен по умолчанию, датасорс: `jdbc:postgresql://localhost:5000/payflow_dev`, пользователь `payflow`/`payflow`.

## Домен

`User` → `Account` (1:N) → `Transaction` (1:N, append-only леджер). Деньги — только `BigDecimal`. Полное описание бизнес-правил и API — в исходном ТЗ (`PayFlow_TZ_RU.docx`).

## Пройденные этапы и мины

Каждая мина была сначала намеренно допущена и живьём продемонстрирована (curl/PowerShell/JUnit), затем исправлена.

### Этап 1 — Доменная модель

**Мина №1 — `double` для денег.**
`0.1 + 0.2 != 0.3` в double — доказано тестом [`MoneyPrecisionDemoTest`](src/test/java/com/payflow/MoneyPrecisionDemoTest.java). Исправление: everywhere `BigDecimal`, колонки `precision=19, scale=2`.

**Мина №2 — наивный equals/hashCode на JPA-сущности.**
IDE-генерируемый equals по всем полям ломается в `Set` (hashCode меняется при изменении полей managed-сущности) и с Hibernate-прокси (`proxy.getClass() != Entity.class`). Исправление: equals только по `id`, константный `hashCode()`, сравнение классов через `HibernateProxy`. См. `User`, `Account`, `Transaction`.

**Мина №3 — `@ManyToOne` по умолчанию EAGER.**
Явно указан `FetchType.LAZY` на `Account.user` и `Transaction.account`.

### Этап 2 — CRUD, DTO, валидация

**Мина №4 — прямой возврат Entity из контроллера.**
Живой эксперимент: `POST /api/accounts` вернул `user` целиком (включая внутреннее поле `version`), а `GET` того же ресурса упал с `500 InvalidDefinitionException` на Hibernate-прокси — один код, два разных поведения в зависимости от состояния persistence-контекста. Исправление: DTO-record'ы (`AccountResponse` и др.) вместо Entity.

**Мина №5 — потеря точности денег в JSON.**
`spring.jackson.serialization.write-bigdecimal-as-plain: true` в `application.yml` — не даёт Jackson писать деньги в scientific notation.

**Мина №6 — где валидировать.**
Bean Validation (`@NotBlank`, `@Email`, `@DecimalMin`) на DTO — формат. Проверки типа "email уже занят" / "пользователь не VERIFIED" — в сервисном слое.

### Этап 3 — Deposit / Withdraw

**Мина №7 — нарушение атомарности.**
Без `@Transactional`: баланс списался (500 → 200 после демо), а запись в леджере не появилась (осталась только 1 запись вместо 2). Исправление: `@Transactional` на весь метод сервиса — баланс и леджер коммитятся или откатываются вместе.

**Мина №8 — self-invocation `@Transactional`.**
Доказано через `TransactionSynchronizationManager.isActualTransactionActive()`: вызов `@Transactional`-метода через бин → `true`; вызов того же метода через `this.` изнутри класса → `false`. Прокси Spring не участвует в вызове через `this`, аннотация тихо игнорируется.

### Этап 4 — Transfer и отчёты

**Мина №9 — незавершённый перевод.**
Без `@Transactional`: списание с счёта A закоммитилось (550→450), счёт B не получил ничего — 100 единиц пропали между счетами. Исправление: обе стороны перевода + два леджер-эффекта в одной транзакции ([`AccountService.transfer`](src/main/java/com/payflow/service/AccountService.java)).

**Мина №10 — N+1 в отчёте top-accounts.**
Наивная версия (`findAll()` + `account.getTransactions().size()` в цикле) — **5 SQL-запросов** на 4 счёта. Исправление — `@EntityGraph(attributePaths = "transactions")` в [`AccountRepository`](src/main/java/com/payflow/repository/AccountRepository.java) — тот же результат за **1 запрос** с `LEFT JOIN`.

### Этап 5 — Конкурентность и идемпотентность (сердце проекта)

**Мина №11 — double-spend / lost update.**
5 параллельных списаний по 200 с баланса 1000, в обход `@Version` (bulk update) → баланс **800** вместо 0 (4 списания потеряны). Два способа защиты, оба реализованы и сравнены:
- **Optimistic locking** (`@Version`, уже был в `Account`) — 4 успеха / 1 конфликт (409), баланс точно соответствует числу успехов, данные не портятся.
- **Pessimistic locking** (`@Lock(PESSIMISTIC_WRITE)`, `AccountService.withdrawPessimistic`) — 5/5 успешны, 0 конфликтов, но запросы сериализуются (ждут очереди на строке).

Закреплено тестом [`AccountConcurrencyTest`](src/test/java/com/payflow/AccountConcurrencyTest.java).

**Мина №12 — отсутствие идемпотентности.**
Без `Idempotency-Key`: повтор запроса на вывод — два разных списания, баланс 1000→800. С ключом (`AmountRequest` + заголовок `Idempotency-Key`, поле `Transaction.idempotencyKey`) — второй запрос возвращает тот же результат (тот же `id`, тот же `reference`), баланс 1000→900. Работает и для `/api/transfers`.

### Этап 6 — Тестирование

**Мина №13 — тестовая база ≠ прод-база.**
`@DataJpaTest` по умолчанию пытается подменить датасорс на встроенную БД (обычно H2), но в проекте нет H2 на classpath — только Postgres-драйвер. Подмена просто не найдёт кандидата и упадёт. Решение — `@AutoConfigureTestDatabase(replace = Replace.NONE)` в [`AccountRepositoryTest`](src/test/java/com/payflow/repository/AccountRepositoryTest.java): тест идёт на тот же `payflow_dev`, что и dev, — ровно тот диалект SQL, что и в проде.

Три уровня тестов, каждый — своя часть пирамиды:
- [`AccountRepositoryTest`](src/test/java/com/payflow/repository/AccountRepositoryTest.java) — `@DataJpaTest` на реальном Postgres, каждый тест в своей транзакции (авто-rollback). Отдельно стоит отметить пойманную по пути ловушку: после `save()` сущность остаётся в persistence-контексте с "пустым" полем `transactions`; повторный запрос через `@EntityGraph` возвращает тот же закэшированный instance и не перезаписывает поле. Фикс — `entityManager.flush()+clear()` между записью и чтением, иначе тест проверяет L1-кэш Hibernate, а не сам запрос.
- [`AccountControllerTest`](src/test/java/com/payflow/controller/AccountControllerTest.java) — `@WebMvcTest`, `AccountService` замокан через `@MockitoBean`. Проверяет только веб-слой: маппинг, валидацию, перевод исключений в HTTP-статусы через `@RestControllerAdvice`.
- [`AccountServiceTest`](src/test/java/com/payflow/service/AccountServiceTest.java) — чистый Mockito-юнит без Spring-контекста и БД: бизнес-правила (`InsufficientFundsException`, `AccountFrozenException`, `UserNotVerifiedException`) в изоляции.
- [`AccountConcurrencyTest`](src/test/java/com/payflow/AccountConcurrencyTest.java) — тест конкурентности с Этапа 5.

Итого 15 тестов, все зелёные (`mvn test`).

### Этап 7 — Приближение к production

**Flyway вместо `ddl-auto`.**
[`V1__init_schema.sql`](src/main/resources/db/migration/V1__init_schema.sql) — точная копия схемы, которую раньше создавал Hibernate; [`V2__add_user_auth.sql`](src/main/resources/db/migration/V2__add_user_auth.sql) добавляет `password`/`role`. `ddl-auto: validate` в обоих профилях — Hibernate больше не имеет права трогать схему, только сверяет её с сущностями при старте. Проверено вживую: дропнул `payflow_dev`, поднял приложение с нуля — Flyway применил обе миграции сам, все тесты и эндпоинты отработали на свежесозданной базе.

**HikariCP.**
`application-dev.yml` — маленький пул (5), чтобы утечка соединения была заметна сразу. `application-prod.yml` — пул на 20, `leak-detection-threshold: 30000` для отлова забытых соединений в проде.

**Дневной лимит на вывод — 10 000 000 UZS.**
`TransactionRepository.sumCompletedWithdrawalsInRange` (SUM в БД, не в памяти) + проверка в `AccountService`. Проверено на границе: 9 млн → успех, +2 млн → `422 DailyLimitExceededException` (9+2=11 > 10), +1 млн → успех (9+1=10, ровно на лимите, не превышает).

**Spring Security (USER/ADMIN).**
HTTP Basic, stateless (`SessionCreationPolicy.STATELESS`, CSRF выключен — сессий и cookie нет, отключать нечего). `password` (BCrypt) и `role` — новые поля `User`, никогда не принимаются от клиента напрямую в теле регистрации (`role` всегда `USER` при самостоятельной регистрации — иначе это была бы дыра для самоповышения до ADMIN). `POST /api/users` — `permitAll` (иначе зарегистрироваться будет невозможно), `/api/reports/**` — только `ROLE_ADMIN`, всё остальное — любой аутентифицированный пользователь.

Проверено вживую:
- `GET /api/accounts/{id}` без заголовка `Authorization` → `401`
- то же самое с Basic Auth (email/пароль только что зарегистрированного юзера) → `200`
- `GET /api/reports/daily-volume` тем же юзером (роль `USER`) → `403`
- после ручного `UPDATE users SET role='ADMIN'` тот же запрос с теми же credentials → `200` — роль проверяется на каждый запрос, без кэширования и без релогина.

## Известные ограничения

- Testcontainers не используется — на машине нет Docker; тесты гоняются против локального PostgreSQL (`payflow_dev`), что было осознанным компромиссом с сохранением главного принципа ТЗ "тот же Postgres в dev и в тестах, не H2".
- Идемпотентность реализована как простая проверка "уже обработано?" в начале транзакции — корректно для сценария "клиент словил таймаут и повторил запрос", но не защищена от гонки двух абсолютно одновременных запросов с одним ключом (для этого потребовалась бы отдельная таблица с уникальным constraint и `REQUIRES_NEW`, как в решении Мины №11).
- Повышение роли до `ADMIN` — только вручную через прямой `UPDATE` в базе. Намеренно: эндпоинт "сделай меня админом" в API был бы дырой в безопасности, а не фичей.
- HTTP Basic передаёт креды в каждом запросе (base64, не шифрование) — приемлемо только поверх HTTPS в реальном деплое; в этом учебном окружении трафик локальный и HTTP.
