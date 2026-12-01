package com.astroluxeon.usccourseplanner.service;

import com.astroluxeon.usccourseplanner.dto.preferences.NormalizedPreferences;
import com.astroluxeon.usccourseplanner.dto.preferences.PreferencesRequest;
import com.astroluxeon.usccourseplanner.dto.preferences.PreferencesResponse;
import com.astroluxeon.usccourseplanner.dto.preferences.TimeRangeDto;
import com.astroluxeon.usccourseplanner.model.Preferences;
import com.astroluxeon.usccourseplanner.model.UnavailableTime;
import com.astroluxeon.usccourseplanner.model.enums.CoursePreference;
import com.astroluxeon.usccourseplanner.repository.PreferencesRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Reads and saves a student's scheduling preferences. Every method takes the user id from
 * CurrentUserService, never from the request, so students can only see and change their own.
 */
@Service
public class PreferencesService {

    private final PreferencesRepository repository;
    private final Clock clock;

    @Autowired
    public PreferencesService(PreferencesRepository repository) {
        this(repository, Clock.systemUTC());
    }

    PreferencesService(PreferencesRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    /** Saved preferences, or empty ones with saved=false if the student has none yet. */
    @Transactional(readOnly = true)
    public PreferencesResponse getPreferences(UUID userId) {
        return repository.findById(userId)
                .map(p -> PreferencesResponse.from(toNormalized(p), p.getUpdatedAt()))
                .orElseGet(() -> PreferencesResponse.from(NormalizedPreferences.NONE, null));
    }

    /** The values the planner and plan checks should use for this student. */
    @Transactional(readOnly = true)
    public NormalizedPreferences effectivePreferences(UUID userId) {
        return repository.findById(userId).map(PreferencesService::toNormalized).orElse(NormalizedPreferences.NONE);
    }

    /** Replaces all of the student's preferences. */
    @Transactional
    public PreferencesResponse savePreferences(UUID userId, PreferencesRequest request) {
        NormalizedPreferences normalized = PreferencesNormalizer.normalize(request);
        Preferences entity = repository.findById(userId).orElseGet(() -> new Preferences(userId));
        // Microseconds: the precision of the TIMESTAMP(6) column, so the response matches a later read.
        Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS);
        entity.replace(
                toDecimal(normalized.minUnits()),
                toDecimal(normalized.maxUnits()),
                normalized.daysOff(),
                normalized.unavailableTimes().stream()
                        .map(t -> new UnavailableTime(t.day(), t.start(), t.end()))
                        .toList(),
                normalized.preferredStartTime(),
                normalized.preferredEndTime(),
                normalized.preferredCourses(),
                normalized.excludedCourses(),
                now);
        repository.save(entity);
        return PreferencesResponse.from(normalized, now);
    }

    /** Deletes saved preferences so the planner's defaults apply again. */
    @Transactional
    public void resetPreferences(UUID userId) {
        repository.deleteById(userId);
    }

    static NormalizedPreferences toNormalized(Preferences p) {
        List<DayOfWeek> daysOff = p.getDaysOff().stream().sorted().toList();
        List<TimeRangeDto> unavailable = p.getUnavailableTimes().stream()
                .map(t -> new TimeRangeDto(t.getDayOfWeek(), t.getStartTime(), t.getEndTime()))
                .sorted(Comparator.comparing(TimeRangeDto::day).thenComparing(TimeRangeDto::start))
                .toList();
        return new NormalizedPreferences(
                toDouble(p.getMinUnits()),
                toDouble(p.getMaxUnits()),
                daysOff,
                unavailable,
                p.getPreferredTimeStart(),
                p.getPreferredTimeEnd(),
                coursesWith(p.getCourses(), CoursePreference.PREFERRED),
                coursesWith(p.getCourses(), CoursePreference.EXCLUDED));
    }

    private static List<String> coursesWith(Map<String, CoursePreference> courses, CoursePreference kind) {
        return courses.entrySet().stream()
                .filter(e -> e.getValue() == kind)
                .map(Map.Entry::getKey)
                .sorted()
                .toList();
    }

    private static BigDecimal toDecimal(Double value) {
        return value == null ? null : BigDecimal.valueOf(value);
    }

    private static Double toDouble(BigDecimal value) {
        return value == null ? null : value.doubleValue();
    }
}
