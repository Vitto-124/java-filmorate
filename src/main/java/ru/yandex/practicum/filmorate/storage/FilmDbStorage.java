package ru.yandex.practicum.filmorate.storage;

import lombok.RequiredArgsConstructor;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Component;
import ru.yandex.practicum.filmorate.model.Film;
import ru.yandex.practicum.filmorate.model.Genre;
import ru.yandex.practicum.filmorate.model.Mpa;

import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.*;

@Component("filmDbStorage")
@RequiredArgsConstructor
public class FilmDbStorage implements FilmStorage {
    private final JdbcTemplate jdbcTemplate;

    @Override
    public Collection<Film> findAll() {
        String sql = "SELECT id, name, description, release_date, duration, mpa_id FROM films ORDER BY id";
        List<Film> films = jdbcTemplate.query(sql, (rs, rowNum) -> mapRowToFilm(rs));
        for (Film film : films) {
            enrichFilm(film);
        }
        return films;
    }

    @Override
    public Film create(Film film) {
        String sql = "INSERT INTO films (name, description, release_date, duration, mpa_id) "
                + "VALUES (?, ?, ?, ?, ?)";
        KeyHolder keyHolder = new GeneratedKeyHolder();

        jdbcTemplate.update(connection -> {
            PreparedStatement ps = connection.prepareStatement(sql, new String[]{"id"});
            ps.setString(1, film.getName());
            ps.setString(2, film.getDescription());
            ps.setDate(3, Date.valueOf(film.getReleaseDate()));
            ps.setInt(4, film.getDuration());
            if (film.getMpa() != null && film.getMpa().getId() != null) {
                ps.setInt(5, film.getMpa().getId());
            } else {
                ps.setNull(5, Types.INTEGER);
            }
            return ps;
        }, keyHolder);

        Long generatedId = Objects.requireNonNull(keyHolder.getKey()).longValue();
        film.setId(generatedId);
        saveFilmGenres(film);
        enrichFilm(film);
        return film;
    }

    @Override
    public Film update(Film film) {
        String sql = "UPDATE films SET name = ?, description = ?, release_date = ?, duration = ?, mpa_id = ? "
                + "WHERE id = ?";
        Integer mpaId = (film.getMpa() != null) ? film.getMpa().getId() : null;

        jdbcTemplate.update(
                sql,
                film.getName(),
                film.getDescription(),
                Date.valueOf(film.getReleaseDate()),
                film.getDuration(),
                mpaId,
                film.getId()
        );

        deleteFilmGenres(film.getId());
        saveFilmGenres(film);
        enrichFilm(film);
        return film;
    }

    @Override
    public Optional<Film> findById(long id) {
        String sql = "SELECT id, name, description, release_date, duration, mpa_id FROM films WHERE id = ?";
        try {
            Film film = jdbcTemplate.queryForObject(sql, (rs, rowNum) -> mapRowToFilm(rs), id);
            if (film != null) {
                enrichFilm(film);
            }
            return Optional.ofNullable(film);
        } catch (EmptyResultDataAccessException e) {
            return Optional.empty();
        }
    }

    private void enrichFilm(Film film) {
        if (film.getMpa() != null && film.getMpa().getId() != null) {
            film.setMpa(loadMpa(film.getMpa().getId()));
        }
        film.setGenres(loadFilmGenres(film.getId()));
        film.setLikes(loadFilmLikes(film.getId()));
    }

    private Mpa loadMpa(int mpaId) {
        String sql = "SELECT id, code FROM mpa_ratings WHERE id = ?";
        try {
            return jdbcTemplate.queryForObject(sql, (rs, rowNum) -> {
                Mpa mpa = new Mpa();
                mpa.setId(rs.getInt("id"));
                mpa.setName(rs.getString("code"));
                return mpa;
            }, mpaId);
        } catch (EmptyResultDataAccessException e) {
            return null;
        }
    }

    private Set<Genre> loadFilmGenres(long filmId) {
        String sql = "SELECT g.id, g.name FROM film_genres fg "
                + "JOIN genres g ON fg.genre_id = g.id "
                + "WHERE fg.film_id = ? ORDER BY g.id";
        List<Genre> genres = jdbcTemplate.query(sql, (rs, rowNum) -> {
            Genre genre = new Genre();
            genre.setId(rs.getInt("id"));
            genre.setName(rs.getString("name"));
            return genre;
        }, filmId);
        return new LinkedHashSet<>(genres);
    }

    private Set<Long> loadFilmLikes(long filmId) {
        String sql = "SELECT user_id FROM film_likes WHERE film_id = ?";
        List<Long> likes = jdbcTemplate.query(
                sql,
                (rs, rowNum) -> rs.getLong("user_id"),
                filmId
        );
        return new HashSet<>(likes);
    }

    private void deleteFilmGenres(long filmId) {
        String sql = "DELETE FROM film_genres WHERE film_id = ?";
        jdbcTemplate.update(sql, filmId);
    }

    private void saveFilmGenres(Film film) {
        if (film.getGenres() == null || film.getGenres().isEmpty()) {
            return;
        }
        Set<Integer> uniqueGenreIds = new LinkedHashSet<>();
        for (Genre genre : film.getGenres()) {
            if (genre != null && genre.getId() != null) {
                uniqueGenreIds.add(genre.getId());
            }
        }
        String sql = "INSERT INTO film_genres (film_id, genre_id) VALUES (?, ?)";
        for (Integer genreId : uniqueGenreIds) {
            jdbcTemplate.update(sql, film.getId(), genreId);
        }
    }

    private Film mapRowToFilm(ResultSet rs) throws SQLException {
        Film film = new Film();
        film.setId(rs.getLong("id"));
        film.setName(rs.getString("name"));
        film.setDescription(rs.getString("description"));
        Date releaseDate = rs.getDate("release_date");
        if (releaseDate != null) {
            film.setReleaseDate(releaseDate.toLocalDate());
        }
        film.setDuration(rs.getInt("duration"));

        int mpaId = rs.getInt("mpa_id");
        if (!rs.wasNull()) {
            Mpa mpa = new Mpa();
            mpa.setId(mpaId);
            film.setMpa(mpa);
        }
        return film;
    }

    @Override
    public void addLike(Long filmId, Long userId) {
        String sql = "MERGE INTO film_likes (film_id, user_id) KEY (film_id, user_id) VALUES (?, ?)";
        jdbcTemplate.update(sql, filmId, userId);
    }

    @Override
    public void removeLike(Long filmId, Long userId) {
        String sql = "DELETE FROM film_likes WHERE film_id = ? AND user_id = ?";
        jdbcTemplate.update(sql, filmId, userId);
    }

    @Override
    public List<Film> getPopularFilms(int count) {
        String sql = "SELECT f.id, f.name, f.description, f.release_date, f.duration, f.mpa_id, "
                + "m.code AS mpa_code "
                + "FROM films f "
                + "LEFT JOIN mpa_ratings m ON f.mpa_id = m.id "
                + "LEFT JOIN film_likes fl ON f.id = fl.film_id "
                + "GROUP BY f.id, f.name, f.description, f.release_date, f.duration, f.mpa_id, m.code "
                + "ORDER BY COUNT(fl.user_id) DESC, f.id ASC "
                + "LIMIT ?";

        List<Film> films = jdbcTemplate.query(sql, (rs, rowNum) -> mapRowToFilmWithMpa(rs), count);
        if (films.isEmpty()) {
            return films;
        }

        loadGenresForFilms(films);
        loadLikesForFilms(films);
        return films;
    }

    private Film mapRowToFilmWithMpa(ResultSet rs) throws SQLException {
        Film film = mapRowToFilm(rs);
        int mpaId = rs.getInt("mpa_id");
        if (!rs.wasNull()) {
            Mpa mpa = new Mpa();
            mpa.setId(mpaId);
            mpa.setName(rs.getString("mpa_code"));
            film.setMpa(mpa);
        }
        return film;
    }

    private void loadGenresForFilms(List<Film> films) {
        Map<Long, Film> filmsById = new LinkedHashMap<>();
        for (Film film : films) {
            film.setGenres(new LinkedHashSet<>());
            filmsById.put(film.getId(), film);
        }

        String inSql = String.join(",", Collections.nCopies(filmsById.size(), "?"));
        String sql = "SELECT fg.film_id, g.id, g.name "
                + "FROM film_genres fg "
                + "JOIN genres g ON fg.genre_id = g.id "
                + "WHERE fg.film_id IN (" + inSql + ") "
                + "ORDER BY fg.film_id, g.id";

        jdbcTemplate.query(sql, rs -> {
            long filmId = rs.getLong("film_id");
            Film film = filmsById.get(filmId);
            if (film != null) {
                Genre genre = new Genre();
                genre.setId(rs.getInt("id"));
                genre.setName(rs.getString("name"));
                film.getGenres().add(genre);
            }
        }, filmsById.keySet().toArray());
    }

    private void loadLikesForFilms(List<Film> films) {
        Map<Long, Film> filmsById = new LinkedHashMap<>();
        for (Film film : films) {
            film.setLikes(new HashSet<>());
            filmsById.put(film.getId(), film);
        }

        String inSql = String.join(",", Collections.nCopies(filmsById.size(), "?"));
        String sql = "SELECT film_id, user_id "
                + "FROM film_likes "
                + "WHERE film_id IN (" + inSql + ")";

        jdbcTemplate.query(sql, rs -> {
            long filmId = rs.getLong("film_id");
            Film film = filmsById.get(filmId);
            if (film != null) {
                film.getLikes().add(rs.getLong("user_id"));
            }
        }, filmsById.keySet().toArray());
    }
}
