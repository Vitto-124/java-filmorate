package ru.yandex.practicum.filmorate.storage;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import ru.yandex.practicum.filmorate.exception.NotFoundException;
import ru.yandex.practicum.filmorate.model.User;

import java.util.*;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Collectors;

@Component
@Slf4j
public class InMemoryUserStorage implements UserStorage {
    private final Map<Long, User> users = new HashMap<>();
    private final AtomicLong globalId = new AtomicLong(0);

    @Override
    public Collection<User> findAll() {
        return users.values();
    }

    @Override
    public User create(User user) {
        user.setId(getNextId());
        if (user.getFriends() == null) {
            user.setFriends(new HashSet<>());
        }
        users.put(user.getId(), user);
        log.info("Создан пользователь: id={}, login={}", user.getId(), user.getLogin());
        return user;
    }

    @Override
    public User update(User user) {
        users.put(user.getId(), user);
        log.info("Обновлен пользователь: id={}, login={}", user.getId(), user.getLogin());
        return user;
    }

    @Override
    public Optional<User> findById(long id) {
        return Optional.ofNullable(users.get(id));
    }

    private long getNextId() {
        return globalId.incrementAndGet();
    }

    @Override
    public void addFriend(Long userId, Long friendId) {
        User user = findById(userId)
                .orElseThrow(() -> new NotFoundException("Пользователь с id=" + userId + " не найден"));
        if (user.getFriends() == null) {
            user.setFriends(new HashSet<>());
        }
        user.getFriends().add(friendId);
    }

    @Override
    public void removeFriend(Long userId, Long friendId) {
        User user = findById(userId)
                .orElseThrow(() -> new NotFoundException("Пользователь с id=" + userId + " не найден"));
        if (user.getFriends() != null) {
            user.getFriends().remove(friendId);
        }
    }

    @Override
    public List<User> getFriends(Long userId) {
        User user = findById(userId)
                .orElseThrow(() -> new NotFoundException("Пользователь с id=" + userId + " не найден"));
        if (user.getFriends() == null || user.getFriends().isEmpty()) {
            return List.of();
        }
        return user.getFriends().stream()
                .map(this::findById)
                .flatMap(Optional::stream)
                .sorted(Comparator.comparingLong(User::getId))
                .collect(Collectors.toList());
    }

    @Override
    public List<User> getCommonFriends(Long userId, Long otherUserId) {
        User user = findById(userId)
                .orElseThrow(() -> new NotFoundException("Пользователь с id=" + userId + " не найден"));
        User otherUser = findById(otherUserId)
                .orElseThrow(() -> new NotFoundException("Пользователь с id=" + otherUserId + " не найден"));

        Set<Long> userFriends = user.getFriends() != null ? user.getFriends() : Set.of();
        Set<Long> otherFriends = otherUser.getFriends() != null ? otherUser.getFriends() : Set.of();

        return userFriends.stream()
                .filter(otherFriends::contains)
                .map(this::findById)
                .flatMap(Optional::stream)
                .sorted(Comparator.comparingLong(User::getId))
                .collect(Collectors.toList());
    }
}