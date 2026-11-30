package ru.yandex.practicum.filmorate;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.jdbc.JdbcTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import ru.yandex.practicum.filmorate.model.Film;
import ru.yandex.practicum.filmorate.model.Genre;
import ru.yandex.practicum.filmorate.model.Mpa;
import ru.yandex.practicum.filmorate.storage.FilmDbStorage;

import java.time.LocalDate;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

@JdbcTest
@AutoConfigureTestDatabase
@Import(FilmDbStorage.class)
class FilmDbStorageTest {
    private final FilmDbStorage filmStorage;
    private final JdbcTemplate jdbcTemplate;

    @Autowired
    FilmDbStorageTest(FilmDbStorage filmStorage, JdbcTemplate jdbcTemplate) {
        this.filmStorage = filmStorage;
        this.jdbcTemplate = jdbcTemplate;
    }

    @BeforeEach
    void setUp() {
        jdbcTemplate.update(
                "MERGE INTO mpa_ratings (id, code, description) KEY (id) VALUES "
                        + "(1, 'G', 'General audiences'), "
                        + "(2, 'PG', 'Parental guidance suggested'), "
                        + "(3, 'PG-13', 'Parents strongly cautioned')"
        );
        jdbcTemplate.update(
                "MERGE INTO genres (id, name) KEY (id) VALUES "
                        + "(1, 'Комедия'), "
                        + "(2, 'Драма'), "
                        + "(4, 'Фантастика')"
        );
    }

    @Test
    void testCreateAndFindFilmByIdWithMpaAndGenres() {
        Mpa mpa = new Mpa();
        mpa.setId(3);

        Genre sciFi = new Genre();
        sciFi.setId(4);
        Genre drama = new Genre();
        drama.setId(2);
        Set<Genre> genres = new LinkedHashSet<>();
        genres.add(sciFi);
        genres.add(drama);

        Film film = new Film();
        film.setName("Интерстеллар");
        film.setDescription("Научная фантастика");
        film.setReleaseDate(LocalDate.of(2014, 11, 6));
        film.setDuration(169);
        film.setMpa(mpa);
        film.setGenres(genres);

        Film created = filmStorage.create(film);
        Optional<Film> found = filmStorage.findById(created.getId());

        assertThat(found)
                .isPresent()
                .hasValueSatisfying(f -> {
                    assertThat(f.getId()).isEqualTo(created.getId());
                    assertThat(f.getName()).isEqualTo("Интерстеллар");
                    assertThat(f.getDescription()).isEqualTo("Научная фантастика");
                    assertThat(f.getReleaseDate()).isEqualTo(LocalDate.of(2014, 11, 6));
                    assertThat(f.getDuration()).isEqualTo(169);
                    assertThat(f.getMpa()).isNotNull();
                    assertThat(f.getMpa().getId()).isEqualTo(3);
                    assertThat(f.getMpa().getName()).isEqualTo("PG-13");
                    assertThat(f.getGenres())
                            .extracting(Genre::getId)
                            .containsExactlyInAnyOrder(2, 4);
                });
    }

    @Test
    void testUpdateFilmAndFindAll() {
        Mpa mpa = new Mpa();
        mpa.setId(1);

        Genre comedy = new Genre();
        comedy.setId(1);

        Film film = new Film();
        film.setName("Фильм 1");
        film.setDescription("Описание 1");
        film.setReleaseDate(LocalDate.of(2000, 1, 1));
        film.setDuration(90);
        film.setMpa(mpa);
        film.setGenres(Set.of(comedy));

        Film created = filmStorage.create(film);

        Mpa updatedMpa = new Mpa();
        updatedMpa.setId(2);
        created.setName("Фильм 1 обновлённый");
        created.setDescription("Новое описание");
        created.setDuration(105);
        created.setMpa(updatedMpa);
        created.setGenres(Set.of());

        filmStorage.update(created);

        Collection<Film> all = filmStorage.findAll();
        assertThat(all).hasSize(1);

        Optional<Film> updated = filmStorage.findById(created.getId());
        assertThat(updated)
                .isPresent()
                .get()
                .satisfies(f -> {
                    assertThat(f.getName()).isEqualTo("Фильм 1 обновлённый");
                    assertThat(f.getDescription()).isEqualTo("Новое описание");
                    assertThat(f.getDuration()).isEqualTo(105);
                    assertThat(f.getMpa().getId()).isEqualTo(2);
                    assertThat(f.getMpa().getName()).isEqualTo("PG");
                    assertThat(f.getGenres()).isEmpty();
                });
    }

    @Test
    void testFilmLikesPersistedInDb() {
        Film film = new Film();
        film.setName("Тест лайков");
        film.setDescription("Проверка film_likes");
        film.setReleaseDate(LocalDate.of(2010, 5, 10));
        film.setDuration(120);
        Film created = filmStorage.create(film);

        jdbcTemplate.update(
                "INSERT INTO users (id, email, login, name, birthday) VALUES (?, ?, ?, ?, ?)",
                100L, "u100@example.com", "u100", "User 100", LocalDate.of(1994, 4, 1)
        );
        jdbcTemplate.update(
                "MERGE INTO film_likes (film_id, user_id) KEY (film_id, user_id) VALUES (?, ?)",
                created.getId(), 100L
        );

        Optional<Film> found = filmStorage.findById(created.getId());
        assertThat(found)
                .isPresent()
                .get()
                .satisfies(f -> assertThat(f.getLikes()).containsExactly(100L));
    }
}
