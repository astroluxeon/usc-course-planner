package com.astroluxeon.usccourseplanner.service;

import com.astroluxeon.usccourseplanner.dto.preferences.NormalizedPreferences;
import com.astroluxeon.usccourseplanner.dto.preferences.PreferencesRequest;
import com.astroluxeon.usccourseplanner.dto.preferences.TimeRangeDto;
import com.astroluxeon.usccourseplanner.exception.InvalidPreferencesException;
import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;

/**
 * Validation and clean-up rules for scheduling preferences, kept free of Spring so they are easy
 * to unit test and can be reused for guest input that is never saved.
 *
 * <p>Unit limits follow the detailed design: if only a maximum is given the minimum defaults to 12,
 * if only a minimum is given the maximum defaults to 18, the minimum can't go below 8 and the
 * maximum can't go above 22. A default never overrides the value the student did enter, so
 * "max 10" gives 10-10, not an error.
 */
public final class PreferencesNormalizer {

    public static final double DEFAULT_MIN_UNITS = 12;
    public static final double DEFAULT_MAX_UNITS = 18;
    public static final double MIN_UNITS_FLOOR = 8;
    public static final double MAX_UNITS_CAP = 22;

    static final int MAX_UNAVAILABLE_TIMES = 50;
    static final int MAX_COURSES_PER_LIST = 25;

    /**
     * Department letters, a separator, three digits, and any suffix letters: "CSCI 104L",
     * "WRIT-150", "IR 101xgw". USC's suffixes combine, so one letter is not enough: the GE
     * markers (g, m, p, w), the credit restriction x and the lab L stack into real codes such
     * as PHYS 151Lg and MUSC 200mgw. The width matches CourseDataService.validateCourse, so a
     * code a student can type is a code the catalog can hold.
     */
    private static final Pattern COURSE_ID = Pattern.compile("^([A-Z]{2,5})[ -]?(\\d{3}[A-Z]{0,4})$");

    private static final Set<DayOfWeek> WEEKDAYS = EnumSet.range(DayOfWeek.MONDAY, DayOfWeek.FRIDAY);

    private PreferencesNormalizer() {
    }

    /** @throws InvalidPreferencesException with a message the student can act on */
    public static NormalizedPreferences normalize(PreferencesRequest request) {
        if (request == null) {
            return NormalizedPreferences.NONE;
        }
        Double[] units = units(request.minUnits(), request.maxUnits());
        List<DayOfWeek> daysOff = daysOff(request.daysOff());
        List<TimeRangeDto> unavailable = unavailableTimes(request.unavailableTimes());
        checkPreferredWindow(request.preferredStartTime(), request.preferredEndTime());
        List<String> preferred = courseIds(request.preferredCourses(), "preferred");
        List<String> excluded = courseIds(request.excludedCourses(), "excluded");
        for (String id : preferred) {
            if (excluded.contains(id)) {
                throw new InvalidPreferencesException(id + " can't be both preferred and excluded.");
            }
        }
        return new NormalizedPreferences(units[0], units[1], daysOff, unavailable,
                request.preferredStartTime(), request.preferredEndTime(), preferred, excluded);
    }

    /** Returns {min, max}: both null, or both set. */
    static Double[] units(Double min, Double max) {
        if (min == null && max == null) {
            return new Double[] {null, null};
        }
        checkUnitValue(min, "Minimum");
        checkUnitValue(max, "Maximum");
        if (min != null && min < MIN_UNITS_FLOOR) {
            throw new InvalidPreferencesException("Minimum units can't be below " + format(MIN_UNITS_FLOOR) + ".");
        }
        if (max != null && max > MAX_UNITS_CAP) {
            throw new InvalidPreferencesException("Maximum units can't be above " + format(MAX_UNITS_CAP) + ".");
        }
        if (max != null && max < MIN_UNITS_FLOOR) {
            throw new InvalidPreferencesException("Maximum units can't be below " + format(MIN_UNITS_FLOOR) + ".");
        }
        if (min != null && min > MAX_UNITS_CAP) {
            throw new InvalidPreferencesException("Minimum units can't be above " + format(MAX_UNITS_CAP) + ".");
        }
        double effectiveMin = min != null ? min : Math.min(DEFAULT_MIN_UNITS, max);
        double effectiveMax = max != null ? max : Math.max(DEFAULT_MAX_UNITS, min);
        if (effectiveMin > effectiveMax) {
            throw new InvalidPreferencesException("Minimum units (" + format(effectiveMin)
                    + ") can't be more than maximum units (" + format(effectiveMax) + ").");
        }
        return new Double[] {effectiveMin, effectiveMax};
    }

    private static void checkUnitValue(Double value, String label) {
        if (value == null) {
            return;
        }
        if (value.isNaN() || value.isInfinite()) {
            throw new InvalidPreferencesException(label + " units must be a number.");
        }
        if (BigDecimal.valueOf(value).stripTrailingZeros().scale() > 1) {
            throw new InvalidPreferencesException(label + " units can have at most one decimal place.");
        }
    }

    static List<DayOfWeek> daysOff(List<DayOfWeek> days) {
        if (days == null) {
            return List.of();
        }
        // Not days.contains(null): immutable lists such as List.of(...) throw on that.
        if (days.stream().anyMatch(Objects::isNull)) {
            throw new InvalidPreferencesException("Days off can't contain an empty day.");
        }
        Set<DayOfWeek> sorted = new TreeSet<>(days);
        if (sorted.containsAll(WEEKDAYS)) {
            throw new InvalidPreferencesException("You can't block every weekday; no schedule would fit.");
        }
        return List.copyOf(sorted);
    }

    /** Validates each block, then merges blocks that overlap or touch on the same day. */
    static List<TimeRangeDto> unavailableTimes(List<TimeRangeDto> ranges) {
        if (ranges == null || ranges.isEmpty()) {
            return List.of();
        }
        if (ranges.size() > MAX_UNAVAILABLE_TIMES) {
            throw new InvalidPreferencesException("You can add at most " + MAX_UNAVAILABLE_TIMES + " unavailable times.");
        }
        List<TimeRangeDto> sorted = new ArrayList<>();
        for (TimeRangeDto range : ranges) {
            if (range == null || range.day() == null || range.start() == null || range.end() == null) {
                throw new InvalidPreferencesException("Each unavailable time needs a day, a start time and an end time.");
            }
            if (!range.start().isBefore(range.end())) {
                throw new InvalidPreferencesException("Unavailable time on " + dayName(range.day())
                        + " must start before it ends.");
            }
            sorted.add(range);
        }
        sorted.sort(Comparator.comparing(TimeRangeDto::day).thenComparing(TimeRangeDto::start));

        List<TimeRangeDto> merged = new ArrayList<>();
        for (TimeRangeDto range : sorted) {
            TimeRangeDto last = merged.isEmpty() ? null : merged.getLast();
            if (last != null && last.day() == range.day() && !range.start().isAfter(last.end())) {
                LocalTime end = range.end().isAfter(last.end()) ? range.end() : last.end();
                merged.set(merged.size() - 1, new TimeRangeDto(last.day(), last.start(), end));
            } else {
                merged.add(range);
            }
        }
        return List.copyOf(merged);
    }

    private static void checkPreferredWindow(LocalTime start, LocalTime end) {
        if (start != null && end != null && !start.isBefore(end)) {
            throw new InvalidPreferencesException("Preferred start time must be before preferred end time.");
        }
    }

    static List<String> courseIds(List<String> ids, String listName) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        Set<String> result = new LinkedHashSet<>();
        for (String raw : ids) {
            result.add(courseId(raw));
        }
        if (result.size() > MAX_COURSES_PER_LIST) {
            throw new InvalidPreferencesException("You can list at most " + MAX_COURSES_PER_LIST + " " + listName + " courses.");
        }
        return List.copyOf(result);
    }

    /**
     * Converts user input such as "csci-104l" or " CSCI  201 " to the catalog's form "CSCI 104L".
     *
     * @throws InvalidPreferencesException if it doesn't look like a course id
     */
    public static String courseId(String raw) {
        String cleaned = raw == null ? "" : raw.trim().replaceAll("\\s+", " ").toUpperCase(Locale.ROOT);
        var matcher = COURSE_ID.matcher(cleaned);
        if (!matcher.matches()) {
            throw new InvalidPreferencesException("\"" + (raw == null ? "" : raw.trim())
                    + "\" isn't a course id. Use a form like CSCI 201.");
        }
        return matcher.group(1) + " " + matcher.group(2);
    }

    /** Like courseId, but leaves anything that isn't a course id as trimmed upper case instead of failing. */
    public static String courseKey(String raw) {
        try {
            return courseId(raw);
        } catch (InvalidPreferencesException e) {
            return raw == null ? "" : raw.trim().toUpperCase(Locale.ROOT);
        }
    }

    static String dayName(DayOfWeek day) {
        String name = day.name();
        return name.charAt(0) + name.substring(1).toLowerCase(Locale.ROOT);
    }

    private static String format(double units) {
        return units == Math.floor(units) ? String.valueOf((long) units) : String.valueOf(units);
    }
}
