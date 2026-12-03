package com.astroluxeon.usccourseplanner.dto.plan;

import com.astroluxeon.usccourseplanner.dto.preferences.PreferencesRequest;
import com.astroluxeon.usccourseplanner.model.enums.SectionType;
import com.astroluxeon.usccourseplanner.model.enums.Term;
import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;

/**
 * Body of POST /api/plans/check: one term's courses with the sections chosen for them.
 * The plan view sends this after the student swaps a course for an alternative or picks
 * another section.
 *
 * <p>Only courseId and sectionId are required. Anything left out is filled in from the course
 * catalog: a section without "meetings" gets its catalog meeting times, and a course without
 * "units" or "name" gets the catalog's. So the plan generator's output (course and section ids)
 * can be checked as is. Send "meetings": [] for a section whose time is TBA.
 *
 * <p>preferences is optional. When it is missing, a signed-in student's saved preferences are
 * used; otherwise only the default unit limits (12-18) apply.
 */
public record PlanCheckRequest(
        @NotNull(message = "courses is required.")
        @Size(max = 40, message = "A plan can have at most 40 courses.")
        List<@Valid @NotNull(message = "courses can't contain an empty entry.") Course> courses,
        PreferencesRequest preferences,
        Term term,
        Integer year) {

    public PlanCheckRequest(List<Course> courses, PreferencesRequest preferences) { this(courses, preferences, null, null); }

    public record Course(
            @NotBlank(message = "Each course needs a courseId.") String courseId,
            String name,
            /* null: use the catalog's units. */
            @DecimalMin(value = "0", message = "Units can't be negative.")
            @DecimalMax(value = "22", message = "A course can't have more than 22 units.")
            Double units,
            List<@Valid @NotNull(message = "sections can't contain an empty entry.") Section> sections) {

        public Course {
            sections = sections == null ? List.of() : sections;
        }
    }

    /** meetings null: look the section up in the catalog. meetings []: time is TBA. */
    public record Section(
            @NotBlank(message = "Each section needs a sectionId.") String sectionId,
            SectionType type,
            List<@Valid @NotNull(message = "meetings can't contain an empty entry.") Meeting> meetings) {
    }

    /** Same shape as the planner's MeetingSlot. No days or no times means TBA, which never conflicts. */
    public record Meeting(
            List<@NotNull(message = "Meeting days can't contain an empty day.") DayOfWeek> days,
            @JsonFormat(pattern = "HH:mm") LocalTime start,
            @JsonFormat(pattern = "HH:mm") LocalTime end) {

        public Meeting {
            days = days == null ? List.of() : days;
        }

        public boolean isTba() {
            return days.isEmpty() || start == null || end == null;
        }
    }
}
