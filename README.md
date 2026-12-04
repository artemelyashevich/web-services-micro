# Недвижимость

Четыре Spring Boot-сервиса на Java 21. У каждого своя база PostgreSQL и миграции Liquibase.

| Сервис | HTTP | База | Функции |
| --- | --- | --- | --- |
| `user-ms` | 8081 | `user_db` | Регистрация, JWT, профиль |
| `property-ms` | 8082 | `property_db` | CRUD, поиск, сортировка, Redis-кэш |
| `rental-ms` | 8083 | `rental_db` | Бронирование, отмена, статус аренды и оплаты |
| `payment-ms` | 8084 | `payment_db` | Балансы, тестовое пополнение, имитация оплаты |

При создании аренды `rental-ms` вызывает `UserDirectory.GetUser` и `PropertyCatalog.GetProperty` по gRPC. Общая библиотека [inernal-utills](libs/inernal-utills) содержит [схемы Protobuf](libs/inernal-utills/src/main/proto/directories.proto), клиенты, проверку внутренних вызовов и контракты сообщений. Каталог кэширует карточки в Redis на 10 минут. Ключ включает версию записи, поэтому после изменения карточки устаревшие ключи перестают использоваться. При недоступности Redis карточка читается из PostgreSQL.

Отдельно в репозитории живёт [`communication-ms`](services/communication-ms) — почтовые уведомления и OTP поверх RabbitMQ/Redis, плюс инфраструктурные сервисы `gateway`/`discovery`/`config-server`. Модули библиотек лежат в [`libs/`](libs), микросервисы — в [`services/`](services).

## Сборка и локальный запуск

```bash
./services/user-ms/mvnw -f parent/pom.xml verify
docker compose up --build -d
```

[Compose](compose.yaml) поднимает четыре базы, RabbitMQ, Redis, Prometheus и сервисы. HTTP и панели мониторинга доступны на `127.0.0.1`. Базы, Redis и gRPC доступны внутри сети Compose. Значения `DB_PASSWORD`, `JWT_ACCESS_SECRET`, `JWT_REFRESH_SECRET`, `GRPC_TOKEN` и `RABBITMQ_PASSWORD` из конфигурации предназначены для локального запуска. Их можно переопределить через переменные окружения или `.env`.

## API

Для защищённых запросов передайте `Authorization: Bearer <accessToken>`. Денежные суммы выражены в целых центах USD.

| Сервис | Метод и путь | Данные |
| --- | --- | --- |
| Пользователи | `POST /api/auth/register` | `email`, `password`, `firstName`, `lastName`, опционально `phone`, `avatarUrl`, `role` (`TENANT` или `LANDLORD`). Возвращает `accessToken` |
| Пользователи | `POST /api/auth/login` | `email`, `password`. Возвращает `accessToken` |
| Пользователи | `GET`, `PUT /api/users/me` | Для обновления передайте `firstName`, `lastName`, опционально `phone`, `avatarUrl`, `bio` |
| Каталог | `GET /api/properties` | Фильтры `q`, `city`, `minPriceCents`, `maxPriceCents`. Сортировка `NEWEST`, `PRICE_ASC`, `PRICE_DESC`. Параметры `page`, `size` |
| Каталог | `GET /api/properties/{id}` | Карточка объекта |
| Каталог | `GET /api/properties/mine` | Только `LANDLORD`: активные объявления текущего пользователя, определённого по JWT; параметры `page`, `size`, сортировка `NEWEST` |
| Каталог | `POST /api/properties`, `PUT /api/properties/{id}` | `title`, `description`, `city`, `address`, `dailyPriceCents`. Только `LANDLORD`; изменение дополнительно проверяет владельца объекта |
| Каталог | `DELETE /api/properties/{id}` | Владелец с ролью `LANDLORD` скрывает объект из каталога, история аренд сохраняется |
| Аренда | `POST /api/rentals` | `propertyId`, `startDate`, `endDate` в формате `YYYY-MM-DD` |
| Аренда | `GET /api/rentals`, `GET /api/rentals/{id}` | Аренды владельца или арендатора. Для списка доступны `page`, `size` |
| Аренда | `POST /api/rentals/{id}/cancel` | Отмена брони в статусе `RESERVED` |
| Аренда | `POST /api/rentals/{id}/payment` | Арендатор запрашивает оплату. Ответ `202 Accepted` |
| Оплата | `GET /api/balance` | Возвращает `balanceCents` и `currency` текущего пользователя |
| Оплата | `POST /api/balance/top-ups` | Тестовое пополнение на `amountCents`. Передайте UUID в заголовке `Idempotency-Key` |

### Бронирование и оплата

1. Создайте объект от имени владельца. От имени другого пользователя создайте аренду для этого объекта. День окончания не входит в период. PostgreSQL отклоняет пересекающиеся активные брони, в том числе при одновременных запросах.
2. Пополните баланс арендатора. Повтор с тем же `Idempotency-Key` и суммой возвращает исходный результат пополнения.
3. Запросите оплату аренды. `rental-ms` сохраняет статус `PAYMENT_PENDING` и сообщение в одной транзакции. Затем отправляет запрос в RabbitMQ.
4. `payment-ms` сохраняет задачу с задержкой от 3000 до 5000 мс, после которой списывает средства у арендатора и зачисляет владельцу одной транзакцией. Повтор сообщения с тем же ID не списывает средства повторно. Время получения результата может включать ожидание в очереди.
5. Проверьте `GET /api/rentals/{id}`. При успехе статус аренды меняется на `PAID`. При недостатке средств она возвращается в `RESERVED` с `paymentStatus=FAILED` и доступна для новой попытки или отмены.

## Мониторинг

Каждый сервис публикует `/actuator/health`, `/actuator/health/readiness` и `/actuator/prometheus`. Prometheus доступен на `http://localhost:9090`, RabbitMQ Management на `http://localhost:15672`. Структурированные JSON-логи доступны через `docker compose logs`. В журналах аренды и оплаты можно сопоставить события по ID платежа.
