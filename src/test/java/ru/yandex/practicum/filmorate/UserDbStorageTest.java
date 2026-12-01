package ru.yandex.practicum.filmorate;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.jdbc.JdbcTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import ru.yandex.practicum.filmorate.model.User;
import ru.yandex.practicum.filmorate.storage.UserDbStorage;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

@JdbcTest
@AutoConfigureTestDatabase
@Import(UserDbStorage.class)
class UserDbStorageTest {
    private final UserDbStorage userStorage;
    private final JdbcTemplate jdbcTemplate;

    @Autowired
    UserDbStorageTest(UserDbStorage userStorage, JdbcTemplate jdbcTemplate) {
        this.userStorage = userStorage;
        this.jdbcTemplate = jdbcTemplate;
    }

    @Test
    void testCreateAndFindUserById() {
        User user = new User();
        user.setEmail("test@example.com");
        user.setLogin("testlogin");
        user.setName("Test User");
        user.setBirthday(LocalDate.of(1994, 4, 1));

        User created = userStorage.create(user);
        Optional<User> found = userStorage.findById(created.getId());

        assertThat(found)
                .isPresent()
                .hasValueSatisfying(u -> {
                    assertThat(u.getId()).isEqualTo(created.getId());
                    assertThat(u.getEmail()).isEqualTo("test@example.com");
                    assertThat(u.getLogin()).isEqualTo("testlogin");
                });
    }

    @Test
    void testFindAllAndUpdateUser() {
        User first = new User();
        first.setEmail("one@example.com");
        first.setLogin("one");
        first.setName("One");
        first.setBirthday(LocalDate.of(1995, 5, 5));
        User created = userStorage.create(first);

        created.setName("Updated One");
        userStorage.update(created);

        Collection<User> all = userStorage.findAll();
        assertThat(all).hasSize(1);
        assertThat(userStorage.findById(created.getId()))
                .isPresent()
                .get()
                .extracting(User::getName)
                .isEqualTo("Updated One");
    }

    @Test
    void testSingleDirectionFriendshipInDb() {
        User u1 = new User();
        u1.setEmail("u1@example.com");
        u1.setLogin("u1");
        u1.setName("U1");
        u1.setBirthday(LocalDate.of(1990, 1, 1));

        User u2 = new User();
        u2.setEmail("u2@example.com");
        u2.setLogin("u2");
        u2.setName("U2");
        u2.setBirthday(LocalDate.of(1991, 2, 2));

        long id1 = userStorage.create(u1).getId();
        long id2 = userStorage.create(u2).getId();

        jdbcTemplate.update(
                "INSERT INTO friendships (user_id, friend_id) VALUES (?, ?)",
                id1,
                id2
        );

        assertThat(userStorage.findById(id1)).isPresent().get()
                .satisfies(u -> assertThat(u.getFriends()).containsExactly(id2));
        assertThat(userStorage.findById(id2)).isPresent().get()
                .satisfies(u -> assertThat(u.getFriends()).isEmpty());
    }

    @Test
    void testAddAndRemoveFriend() {
        User u1 = new User();
        u1.setEmail("friend1@example.com");
        u1.setLogin("friend1");
        u1.setName("Friend 1");
        u1.setBirthday(LocalDate.of(1992, 3, 3));

        User u2 = new User();
        u2.setEmail("friend2@example.com");
        u2.setLogin("friend2");
        u2.setName("Friend 2");
        u2.setBirthday(LocalDate.of(1993, 4, 4));

        long id1 = userStorage.create(u1).getId();
        long id2 = userStorage.create(u2).getId();

        userStorage.addFriend(id1, id2);

        List<User> u1Friends = userStorage.getFriends(id1);
        assertThat(u1Friends).extracting(User::getId).containsExactly(id2);
        assertThat(userStorage.getFriends(id2)).isEmpty();

        userStorage.removeFriend(id1, id2);
        assertThat(userStorage.getFriends(id1)).isEmpty();
    }

    @Test
    void testGetCommonFriends() {
        User u1 = new User();
        u1.setEmail("common1@example.com");
        u1.setLogin("common1");
        u1.setName("Common 1");
        u1.setBirthday(LocalDate.of(1990, 1, 1));

        User u2 = new User();
        u2.setEmail("common2@example.com");
        u2.setLogin("common2");
        u2.setName("Common 2");
        u2.setBirthday(LocalDate.of(1990, 1, 2));

        User sharedFriend = new User();
        sharedFriend.setEmail("shared@example.com");
        sharedFriend.setLogin("shared");
        sharedFriend.setName("Shared Friend");
        sharedFriend.setBirthday(LocalDate.of(1990, 1, 3));

        long id1 = userStorage.create(u1).getId();
        long id2 = userStorage.create(u2).getId();
        long sharedId = userStorage.create(sharedFriend).getId();

        userStorage.addFriend(id1, sharedId);
        userStorage.addFriend(id2, sharedId);

        List<User> common = userStorage.getCommonFriends(id1, id2);
        assertThat(common).extracting(User::getId).containsExactly(sharedId);
    }

}
