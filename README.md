# Схема базы данных Filmorate

Реляционная схема базы данных для сервиса **Filmorate**, спроектированная с учётом требований нормализации (1NF, 2NF, 3NF) и ключевых сценариев работы приложения.

## ER-диаграмма

![ER-диаграмма базы данных Filmorate](er-diagram.png)

## Описание структуры и нормализации

База разделена на основные сущности (`films`, `users`), справочники и связующие таблицы:

* **`films`** — основная информация о фильмах (`id`, `name`, `description`, `release_date`, `duration`, `mpa_id`).
* **`mpa_ratings`** — справочник возрастных рейтингов MPA (`G`, `PG`, `PG-13`, `R`, `NC-17`), вынесенный в отдельную таблицу для соблюдения 3NF.
* **`genres`** и **`film_genres`** — справочник жанров и связующая таблица для связи «многие-ко-многим» (у одного фильма может быть несколько жанров без хранения списков в одном столбце).
* **`film_likes`** — связующая таблица лайков пользователей к фильмам (составной ключ `(film_id, user_id)` исключает дублирование лайка от одного пользователя на один фильм).
* **`users`** — данные пользователей (`id`, `email`, `login`, `name`, `birthday`).
* **`friendships`** и **`friendship_statuses`** — связь между пользователями и статус дружбы (неподтверждённая заявка / подтверждённая дружба), вынесенный в справочник статусов.

## Примеры SQL-запросов

### 1. Получение всех пользователей
```sql
SELECT
    id,
    email,
    login,
    name,
    birthday
FROM users;
```

### 2. Получение всех фильмов с рейтингом MPA и жанрами
```sql
SELECT
    f.id,
    f.name,
    f.description,
    f.release_date,
    f.duration,
    m.code AS mpa_rating,
    STRING_AGG(g.name, ', ') AS genres
FROM films f
LEFT JOIN mpa_ratings m ON f.mpa_id = m.id
LEFT JOIN film_genres fg ON f.id = fg.film_id
LEFT JOIN genres g ON fg.genre_id = g.id
GROUP BY f.id, f.name, f.description, f.release_date, f.duration, m.code;
```

### 3. Топ-N наиболее популярных фильмов по количеству лайков
```sql
SELECT
    f.id,
    f.name,
    f.release_date,
    COUNT(fl.user_id) AS likes_count
FROM films f
LEFT JOIN film_likes fl ON f.id = fl.film_id
GROUP BY f.id, f.name, f.release_date
ORDER BY likes_count DESC, f.id ASC
LIMIT 10;
```

### 4. Список друзей пользователя
```sql
SELECT
    u.id,
    u.login,
    u.name,
    fs.name AS friendship_status
FROM friendships fr
JOIN users u ON fr.friend_id = u.id
JOIN friendship_statuses fs ON fr.status_id = fs.id
WHERE fr.user_id = 1;
```

### 5. Список общих друзей двух пользователей
```sql
SELECT
    u.id,
    u.login,
    u.name
FROM friendships fr1
JOIN friendships fr2 ON fr1.friend_id = fr2.friend_id
JOIN users u ON u.id = fr1.friend_id
WHERE fr1.user_id = 1
  AND fr2.user_id = 2;
```