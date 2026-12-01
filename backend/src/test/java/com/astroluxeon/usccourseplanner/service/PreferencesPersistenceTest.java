package com.astroluxeon.usccourseplanner.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.astroluxeon.usccourseplanner.dto.preferences.PreferencesRequest;
import com.astroluxeon.usccourseplanner.dto.preferences.PreferencesResponse;
import com.astroluxeon.usccourseplanner.dto.preferences.TimeRangeDto;
import com.astroluxeon.usccourseplanner.repository.PreferencesRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceException;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

/**
 * Saves and reads preferences through the real Flyway migrations on an in-memory H2 database
 * (test scope only, no MySQL needed). Covers the testing plan's database cases for preferences.
 */
@DataJpaTest
class PreferencesPersistenceTest {

    /** Keep this persistence slice focused on preferences. */
    @TestConfiguration
    @EnableJpaRepositories(
            basePackageClasses = PreferencesRepository.class,
            includeFilters = @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE,
                    classes = PreferencesRepository.class))
    static class PreferencesRepositoryOnly {
    }

    private static final Instant NOW = Instant.parse("2026-11-27T20:00:00.123456Z");

    @Autowired
    PreferencesRepository repository;

    @Autowired
    EntityManager em;

    PreferencesService service;
    UUID alice;
    UUID bob;

    @BeforeEach
    void setUp() {
        service = new PreferencesService(repository, Clock.fixed(NOW, ZoneOffset.UTC));
        alice = createUser("alice@usc.edu");
        bob = createUser("bob@usc.edu");
    }

    private UUID createUser(String email) {
        UUID id = UUID.randomUUID();
        em.createNativeQuery("INSERT INTO users (id, email, password_hash) VALUES (?, ?, ?)")
                .setParameter(1, id.toString())
                .setParameter(2, email)
                .setParameter(3, "{noop}x")
                .executeUpdate();
        return id;
    }

    private void flushAndClear() {
        em.flush();
        em.clear();
    }

    private static PreferencesRequest full() {
        return new PreferencesRequest(12.0, 18.0,
                List.of(DayOfWeek.FRIDAY),
                List.of(new TimeRangeDto(DayOfWeek.TUESDAY, LocalTime.of(8, 0), LocalTime.of(11, 0)),
                        new TimeRangeDto(DayOfWeek.THURSDAY, LocalTime.of(15, 0), LocalTime.of(17, 0))),
                LocalTime.of(9, 0), LocalTime.of(17, 0),
                List.of("CSCI 310", "MATH 225"), List.of("EE 450"));
    }

    @Test
    void studentWithNothingSavedGetsEmptyPreferences() {
        PreferencesResponse r = service.getPreferences(alice);
        assertThat(r.saved()).isFalse();
        assertThat(r.updatedAt()).isNull();
        assertThat(r.daysOff()).isEmpty();
    }

    @Test
    void savesAndReadsBackEveryField() {
        PreferencesResponse saved = service.savePreferences(alice, full());
        flushAndClear();

        PreferencesResponse read = service.getPreferences(alice);
        assertThat(read).isEqualTo(saved);
        assertThat(read.saved()).isTrue();
        assertThat(read.updatedAt()).isEqualTo(NOW);
        assertThat(read.minUnits()).isEqualTo(12.0);
        assertThat(read.maxUnits()).isEqualTo(18.0);
        assertThat(read.daysOff()).containsExactly(DayOfWeek.FRIDAY);
        assertThat(read.unavailableTimes()).containsExactly(
                new TimeRangeDto(DayOfWeek.TUESDAY, LocalTime.of(8, 0), LocalTime.of(11, 0)),
                new TimeRangeDto(DayOfWeek.THURSDAY, LocalTime.of(15, 0), LocalTime.of(17, 0)));
        assertThat(read.preferredStartTime()).isEqualTo(LocalTime.of(9, 0));
        assertThat(read.preferredEndTime()).isEqualTo(LocalTime.of(17, 0));
        assertThat(read.preferredCourses()).containsExactly("CSCI 310", "MATH 225");
        assertThat(read.excludedCourses()).containsExactly("EE 450");
        Object[] storedTimes = (Object[]) em.createNativeQuery(
                        "SELECT CAST(preferred_time_start AS VARCHAR), CAST(preferred_time_end AS VARCHAR) "
                                + "FROM preferences WHERE user_id = ?")
                .setParameter(1, alice.toString()).getSingleResult();
        assertThat(storedTimes[0].toString()).isEqualTo("09:00:00");
        assertThat(storedTimes[1].toString()).isEqualTo("17:00:00");
    }

    @Test
    void updatingMaxUnitsKeepsMinAndLeavesOtherStudentsAlone() {
        // Testing plan: save 12/18, update max to 20, read back 12/20; other users unchanged.
        service.savePreferences(alice, new PreferencesRequest(12.0, 18.0, null, null, null, null, null, null));
        service.savePreferences(bob, new PreferencesRequest(14.0, 16.0, null, null, null, null, null, null));
        flushAndClear();

        service.savePreferences(alice, new PreferencesRequest(12.0, 20.0, null, null, null, null, null, null));
        flushAndClear();

        assertThat(service.getPreferences(alice).minUnits()).isEqualTo(12.0);
        assertThat(service.getPreferences(alice).maxUnits()).isEqualTo(20.0);
        assertThat(service.getPreferences(bob).minUnits()).isEqualTo(14.0);
        assertThat(service.getPreferences(bob).maxUnits()).isEqualTo(16.0);
    }

    @Test
    void savingReplacesListsInsteadOfAddingToThem() {
        service.savePreferences(alice, full());
        flushAndClear();

        service.savePreferences(alice, new PreferencesRequest(null, null,
                List.of(DayOfWeek.MONDAY),
                List.of(new TimeRangeDto(DayOfWeek.WEDNESDAY, LocalTime.of(12, 0), LocalTime.of(13, 0))),
                null, null, List.of("EE 450"), null));
        flushAndClear();

        PreferencesResponse read = service.getPreferences(alice);
        assertThat(read.minUnits()).isNull();
        assertThat(read.daysOff()).containsExactly(DayOfWeek.MONDAY);
        assertThat(read.unavailableTimes()).hasSize(1);
        // EE 450 moved from excluded to preferred in one save.
        assertThat(read.preferredCourses()).containsExactly("EE 450");
        assertThat(read.excludedCourses()).isEmpty();
    }

    @Test
    void overlappingUnavailableTimesAreStoredMerged() {
        service.savePreferences(alice, new PreferencesRequest(null, null, null, List.of(
                new TimeRangeDto(DayOfWeek.TUESDAY, LocalTime.of(8, 0), LocalTime.of(10, 0)),
                new TimeRangeDto(DayOfWeek.TUESDAY, LocalTime.of(8, 0), LocalTime.of(11, 0))),
                null, null, null, null));
        flushAndClear();

        assertThat(service.getPreferences(alice).unavailableTimes()).containsExactly(
                new TimeRangeDto(DayOfWeek.TUESDAY, LocalTime.of(8, 0), LocalTime.of(11, 0)));
    }

    @Test
    void resetDeletesThePreferencesAndTheirRows() {
        service.savePreferences(alice, full());
        service.savePreferences(bob, full());
        flushAndClear();

        service.resetPreferences(alice);
        flushAndClear();

        assertThat(service.getPreferences(alice).saved()).isFalse();
        assertThat(count("preference_days_off", alice)).isZero();
        assertThat(count("preference_unavailable_times", alice)).isZero();
        assertThat(count("preference_courses", alice)).isZero();
        assertThat(service.getPreferences(bob).saved()).isTrue();
        assertThat(count("preference_courses", bob)).isEqualTo(3);
    }

    @Test
    void resetWithNothingSavedIsFine() {
        service.resetPreferences(alice);
        flushAndClear();
        assertThat(service.getPreferences(alice).saved()).isFalse();
    }

    @Test
    void deletingTheAccountDeletesItsPreferences() {
        service.savePreferences(alice, full());
        flushAndClear();

        em.createNativeQuery("DELETE FROM users WHERE id = ?").setParameter(1, alice.toString()).executeUpdate();

        assertThat(count("preferences", alice)).isZero();
        assertThat(count("preference_unavailable_times", alice)).isZero();
    }

    @Test
    void databaseRejectsPreferencesForAnAccountThatDoesNotExist() {
        UUID nobody = UUID.randomUUID();
        assertThatThrownBy(() -> {
            service.savePreferences(nobody, full());
            em.flush();
        }).isInstanceOf(PersistenceException.class);
    }

    @Test
    void databaseRejectsMinAboveMaxEvenIfTheServiceIsBypassed() {
        service.savePreferences(alice, full());
        flushAndClear();
        assertThatThrownBy(() -> em.createNativeQuery("UPDATE preferences SET min_units = 20 WHERE user_id = ?")
                .setParameter(1, alice.toString())
                .executeUpdate())
                .isInstanceOf(PersistenceException.class);
    }

    private long count(String table, UUID userId) {
        Number n = (Number) em.createNativeQuery("SELECT COUNT(*) FROM " + table + " WHERE user_id = ?")
                .setParameter(1, userId.toString())
                .getSingleResult();
        return n.longValue();
    }
}
