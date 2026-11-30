package ru.yandex.practicum.filmorate.service;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import ru.yandex.practicum.filmorate.exception.NotFoundException;
import ru.yandex.practicum.filmorate.exception.ValidationException;
import ru.yandex.practicum.filmorate.model.User;
import ru.yandex.practicum.filmorate.storage.UserStorage;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class UserService {
    private static final int UNCONFIRMED_STATUS_ID = 1;
    private final UserStorage userStorage;
    private final JdbcTemplate jdbcTemplate;

    public UserService(
            @Qualifier("userDbStorage") UserStorage userStorage,
            JdbcTemplate jdbcTemplate
    ) {
        this.userStorage = userStorage;
        this.jdbcTemplate = jdbcTemplate;
    }

    public Collection<User> findAll() {
        return userStorage.findAll();
    }

    public User create(User user) {
        validateUser(user);
        return userStorage.create(user);
    }

    public User update(User user) {
        if (user.getId() == null) {
            throw new ValidationException("Id пользователя должен быть указан");
        }
        getUserOrThrow(user.getId());
        validateUser(user);
        return userStorage.update(user);
    }

    public User findById(long id) {
        return getUserOrThrow(id);
    }

    public void addFriend(long userId, long friendId) {
        if (userId == friendId) {
            throw new ValidationException("Нельзя добавить самого себя в друзья");
        }
        getUserOrThrow(userId);
        getUserOrThrow(friendId);

        String sql = "MERGE INTO friendships (user_id, friend_id, status_id) "
                + "KEY (user_id, friend_id) VALUES (?, ?, ?)";
        jdbcTemplate.update(sql, userId, friendId, UNCONFIRMED_STATUS_ID);
    }

    public void removeFriend(long userId, long friendId) {
        getUserOrThrow(userId);
        getUserOrThrow(friendId);

        String sql = "DELETE FROM friendships WHERE user_id = ? AND friend_id = ?";
        jdbcTemplate.update(sql, userId, friendId);
    }

    public List<User> getFriends(long userId) {
        getUserOrThrow(userId);
        String sql = "SELECT friend_id FROM friendships WHERE user_id = ? ORDER BY friend_id";
        List<Long> friendIds = jdbcTemplate.query(
                sql,
                (rs, rowNum) -> rs.getLong("friend_id"),
                userId
        );
        return friendIds.stream()
                .map(userStorage::findById)
                .flatMap(Optional::stream)
                .collect(Collectors.toList());
    }

    public List<User> getCommonFriends(long userId, long otherId) {
        getUserOrThrow(userId);
        getUserOrThrow(otherId);

        Set<Long> userFriendIds = getFriendIds(userId);
        Set<Long> otherFriendIds = getFriendIds(otherId);

        return userFriendIds.stream()
                .filter(otherFriendIds::contains)
                .map(userStorage::findById)
                .flatMap(Optional::stream)
                .collect(Collectors.toList());
    }

    private Set<Long> getFriendIds(long userId) {
        String sql = "SELECT friend_id FROM friendships WHERE user_id = ? ORDER BY friend_id";
        List<Long> friendIds = jdbcTemplate.query(
                sql,
                (rs, rowNum) -> rs.getLong("friend_id"),
                userId
        );
        return new LinkedHashSet<>(friendIds);
    }

    private User getUserOrThrow(long id) {
        return userStorage.findById(id)
                .orElseThrow(() -> new NotFoundException("Пользователь с id = " + id + " не найден"));
    }

    private void validateUser(User user) {
        if (user.getLogin() != null && user.getLogin().contains(" ")) {
            throw new ValidationException("Логин не может содержать пробелы");
        }
        if (user.getName() == null || user.getName().isBlank()) {
            user.setName(user.getLogin());
        }
    }
}