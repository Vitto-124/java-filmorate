package ru.yandex.practicum.filmorate.storage;

import lombok.RequiredArgsConstructor;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Component;
import ru.yandex.practicum.filmorate.model.User;

import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

@Component("userDbStorage")
@RequiredArgsConstructor
public class UserDbStorage implements UserStorage {
    private final JdbcTemplate jdbcTemplate;

    @Override
    public Collection<User> findAll() {
        String sql = "SELECT id, email, login, name, birthday FROM users ORDER BY id";
        List<User> users = jdbcTemplate.query(sql, (rs, rowNum) -> mapRowToUser(rs));
        for (User user : users) {
            user.setFriends(loadFriendIds(user.getId()));
        }
        return users;
    }

    @Override
    public User create(User user) {
        String sql = "INSERT INTO users (email, login, name, birthday) VALUES (?, ?, ?, ?)";
        KeyHolder keyHolder = new GeneratedKeyHolder();

        jdbcTemplate.update(connection -> {
            PreparedStatement ps = connection.prepareStatement(sql, new String[]{"id"});
            ps.setString(1, user.getEmail());
            ps.setString(2, user.getLogin());
            ps.setString(3, user.getName());
            ps.setDate(4, Date.valueOf(user.getBirthday()));
            return ps;
        }, keyHolder);

        Long generatedId = Objects.requireNonNull(keyHolder.getKey()).longValue();
        user.setId(generatedId);
        if (user.getFriends() == null) {
            user.setFriends(new HashSet<>());
        }
        return user;
    }

    @Override
    public User update(User user) {
        String sql = "UPDATE users SET email = ?, login = ?, name = ?, birthday = ? WHERE id = ?";
        jdbcTemplate.update(
                sql,
                user.getEmail(),
                user.getLogin(),
                user.getName(),
                Date.valueOf(user.getBirthday()),
                user.getId()
        );
        user.setFriends(loadFriendIds(user.getId()));
        return user;
    }

    @Override
    public Optional<User> findById(long id) {
        String sql = "SELECT id, email, login, name, birthday FROM users WHERE id = ?";
        try {
            User user = jdbcTemplate.queryForObject(sql, (rs, rowNum) -> mapRowToUser(rs), id);
            if (user != null) {
                user.setFriends(loadFriendIds(user.getId()));
            }
            return Optional.ofNullable(user);
        } catch (EmptyResultDataAccessException e) {
            return Optional.empty();
        }
    }

    private Set<Long> loadFriendIds(long userId) {
        String sql = "SELECT friend_id FROM friendships WHERE user_id = ?";
        List<Long> friendIds = jdbcTemplate.query(
                sql,
                (rs, rowNum) -> rs.getLong("friend_id"),
                userId
        );
        return new HashSet<>(friendIds);
    }

    private User mapRowToUser(ResultSet rs) throws SQLException {
        User user = new User();
        user.setId(rs.getLong("id"));
        user.setEmail(rs.getString("email"));
        user.setLogin(rs.getString("login"));
        user.setName(rs.getString("name"));
        Date birthday = rs.getDate("birthday");
        if (birthday != null) {
            user.setBirthday(birthday.toLocalDate());
        }
        return user;
    }

    @Override
    public void addFriend(Long userId, Long friendId) {
        String sql = "MERGE INTO friendships (user_id, friend_id) KEY (user_id, friend_id) VALUES (?, ?)";
        jdbcTemplate.update(sql, userId, friendId);
    }

    @Override
    public void removeFriend(Long userId, Long friendId) {
        String sql = "DELETE FROM friendships WHERE user_id = ? AND friend_id = ?";
        jdbcTemplate.update(sql, userId, friendId);
    }

    @Override
    public List<User> getFriends(Long userId) {
        String sql = "SELECT u.id, u.email, u.login, u.name, u.birthday "
                + "FROM friendships f "
                + "JOIN users u ON f.friend_id = u.id "
                + "WHERE f.user_id = ? "
                + "ORDER BY u.id";
        List<User> friends = jdbcTemplate.query(sql, (rs, rowNum) -> mapRowToUser(rs), userId);
        for (User friend : friends) {
            friend.setFriends(loadFriendIds(friend.getId()));
        }
        return friends;
    }

    @Override
    public List<User> getCommonFriends(Long userId, Long otherUserId) {
        String sql = "SELECT u.id, u.email, u.login, u.name, u.birthday "
                + "FROM friendships f1 "
                + "JOIN friendships f2 ON f1.friend_id = f2.friend_id "
                + "JOIN users u ON f1.friend_id = u.id "
                + "WHERE f1.user_id = ? AND f2.user_id = ? "
                + "ORDER BY u.id";
        List<User> commonFriends = jdbcTemplate.query(
                sql,
                (rs, rowNum) -> mapRowToUser(rs),
                userId,
                otherUserId
        );
        for (User friend : commonFriends) {
            friend.setFriends(loadFriendIds(friend.getId()));
        }
        return commonFriends;
    }
}
