package com.astroluxeon.usccourseplanner.model;

import com.astroluxeon.usccourseplanner.model.enums.CoursePreference;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.MapKeyColumn;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalTime;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * A student's scheduling preferences: unit limits, days off, unavailable times, a preferred
 * time window, and courses they do or don't want. One row per account, keyed by user id.
 * Values are stored already normalized by PreferencesNormalizer.
 */
@Entity
@Table(name = "preferences")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Preferences {

    @Id
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "user_id", length = 36, nullable = false, updatable = false)
    private UUID userId;

    @Column(name = "min_units", precision = 3, scale = 1)
    private BigDecimal minUnits;

    @Column(name = "max_units", precision = 3, scale = 1)
    private BigDecimal maxUnits;

    @Column(name = "preferred_time_start")
    private LocalTime preferredTimeStart;

    @Column(name = "preferred_time_end")
    private LocalTime preferredTimeEnd;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "preference_days_off", joinColumns = @JoinColumn(name = "user_id"))
    @Enumerated(EnumType.STRING)
    @Column(name = "day_of_week", nullable = false)
    private Set<DayOfWeek> daysOff = new HashSet<>();

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "preference_unavailable_times", joinColumns = @JoinColumn(name = "user_id"))
    private Set<UnavailableTime> unavailableTimes = new HashSet<>();

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "preference_courses", joinColumns = @JoinColumn(name = "user_id"))
    @MapKeyColumn(name = "course_id", length = 16)
    @Enumerated(EnumType.STRING)
    @Column(name = "preference", nullable = false)
    private Map<String, CoursePreference> courses = new HashMap<>();

    public Preferences(UUID userId) {
        this.userId = userId;
    }

    /** Replaces every value; the caller passes normalized input. */
    public void replace(BigDecimal minUnits, BigDecimal maxUnits,
                        Collection<DayOfWeek> daysOff, Collection<UnavailableTime> unavailableTimes,
                        LocalTime preferredTimeStart, LocalTime preferredTimeEnd,
                        Collection<String> preferredCourses, Collection<String> excludedCourses,
                        Instant now) {
        this.minUnits = minUnits;
        this.maxUnits = maxUnits;
        this.preferredTimeStart = preferredTimeStart;
        this.preferredTimeEnd = preferredTimeEnd;
        this.daysOff.clear();
        this.daysOff.addAll(daysOff);
        this.unavailableTimes.clear();
        this.unavailableTimes.addAll(unavailableTimes);
        this.courses.clear();
        preferredCourses.forEach(id -> this.courses.put(id, CoursePreference.PREFERRED));
        excludedCourses.forEach(id -> this.courses.put(id, CoursePreference.EXCLUDED));
        this.updatedAt = now;
    }
}
