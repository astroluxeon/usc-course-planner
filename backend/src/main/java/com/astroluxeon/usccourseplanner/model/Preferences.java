package com.astroluxeon.usccourseplanner.model;

import com.astroluxeon.usccourseplanner.model.enums.CoursePreference;
import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.SqlTypes;

import java.time.DayOfWeek;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Represents a student's preferred units, days off, unavailable times, class
 * times, and courses they do or don't want. One row per user; the user's ID
 * is the primary key. A null field means "not set".
 *
 * Unit rules from the design doc: if only one limit is set, the other one
 * defaults to 12 (min) or 18 (max). Limits are always between 8 and 22.
 * The database enforces the 8-22 range and min <= max with CHECK constraints.
 */
@Entity
@Table(name = "preferences")
public class Preferences {

    public static final int UNITS_FLOOR = 8;
    public static final int UNITS_CAP = 22;
    public static final int DEFAULT_MIN_UNITS = 12;
    public static final int DEFAULT_MAX_UNITS = 18;

    @Id
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "user_id", length = 36, nullable = false, updatable = false)
    private UUID userId;

    @Column(name = "min_units")
    private Integer minUnits;

    @Column(name = "max_units")
    private Integer maxUnits;

    @Column(name = "preferred_time_start")
    private LocalTime preferredTimeStart;

    @Column(name = "preferred_time_end")
    private LocalTime preferredTimeEnd;

    @ElementCollection
    @CollectionTable(name = "preference_days_off", joinColumns = @JoinColumn(name = "user_id"))
    @Enumerated(EnumType.STRING)
    @Column(name = "day_of_week", nullable = false, length = 10)
    private Set<DayOfWeek> daysOff = new HashSet<>();

    @ElementCollection
    @CollectionTable(name = "preference_unavailable_times", joinColumns = @JoinColumn(name = "user_id"))
    private Set<UnavailableTime> unavailableTimes = new HashSet<>();

    /** Course code ("CSCI 201") to INCLUDE or EXCLUDE. */
    @ElementCollection
    @CollectionTable(name = "preference_courses", joinColumns = @JoinColumn(name = "user_id"))
    @MapKeyColumn(name = "course_code", length = 20)
    @Enumerated(EnumType.STRING)
    @Column(name = "preference", nullable = false, length = 10)
    private Map<String, CoursePreference> coursePreferences = new HashMap<>();

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    protected Preferences() {}

    public Preferences(UUID userId) {
        if (userId == null) throw new IllegalArgumentException("userId is required");
        this.userId = userId;
    }

    /** Min units to plan for: the saved value, or 12 if only the max (or nothing) is set. */
    public int effectiveMinUnits() {
        return minUnits != null ? minUnits : Math.min(DEFAULT_MIN_UNITS, effectiveMaxIfSet());
    }

    /** Max units to plan for: the saved value, or 18 if only the min (or nothing) is set. */
    public int effectiveMaxUnits() {
        return maxUnits != null ? maxUnits : Math.max(DEFAULT_MAX_UNITS, minUnits != null ? minUnits : 0);
    }

    private int effectiveMaxIfSet() {
        return maxUnits != null ? maxUnits : DEFAULT_MAX_UNITS;
    }

    /**
     * Sets both unit limits at once. Either may be null. Throws
     * IllegalArgumentException if a value is outside 8-22 or min > max,
     * so callers can turn it into a 400 response.
     */
    public void setUnitLimits(Integer min, Integer max) {
        checkUnits("minUnits", min);
        checkUnits("maxUnits", max);
        if (min != null && max != null && min > max) {
            throw new IllegalArgumentException("minUnits (" + min + ") must not be greater than maxUnits (" + max + ")");
        }
        this.minUnits = min;
        this.maxUnits = max;
    }

    /** Sets the preferred time window. Both null clears it. */
    public void setPreferredTimes(LocalTime start, LocalTime end) {
        if (start != null && end != null && !end.isAfter(start)) {
            throw new IllegalArgumentException("preferredTimeEnd must be after preferredTimeStart");
        }
        this.preferredTimeStart = start;
        this.preferredTimeEnd = end;
    }

    private static void checkUnits(String name, Integer value) {
        if (value != null && (value < UNITS_FLOOR || value > UNITS_CAP)) {
            throw new IllegalArgumentException(name + " must be between " + UNITS_FLOOR + " and " + UNITS_CAP + ", got " + value);
        }
    }

    public UUID getUserId() { return userId; }
    public Integer getMinUnits() { return minUnits; }
    public Integer getMaxUnits() { return maxUnits; }
    public LocalTime getPreferredTimeStart() { return preferredTimeStart; }
    public LocalTime getPreferredTimeEnd() { return preferredTimeEnd; }
    public Set<DayOfWeek> getDaysOff() { return daysOff; }
    public Set<UnavailableTime> getUnavailableTimes() { return unavailableTimes; }
    public Map<String, CoursePreference> getCoursePreferences() { return coursePreferences; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }

    /** Replaces the days off. */
    public void setDaysOff(Set<DayOfWeek> days) {
        daysOff.clear();
        if (days != null && !days.isEmpty()) daysOff.addAll(EnumSet.copyOf(days));
    }
}
