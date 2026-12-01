package com.astroluxeon.usccourseplanner.model;

import com.astroluxeon.usccourseplanner.model.enums.RequirementType;
import com.astroluxeon.usccourseplanner.model.enums.Term;
import org.junit.jupiter.api.Test;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Unit tests for validation and defaults on the user-data entities. No database. */
class DomainRulesTest {

    final UUID user = UUID.randomUUID();

    @Test
    void unitDefaultsFollowTheDesignDoc() {
        Preferences p = new Preferences(user);
        assertThat(p.effectiveMinUnits()).isEqualTo(12);
        assertThat(p.effectiveMaxUnits()).isEqualTo(18);

        p.setUnitLimits(null, 16);       // only max set -> min defaults to 12
        assertThat(p.effectiveMinUnits()).isEqualTo(12);
        assertThat(p.effectiveMaxUnits()).isEqualTo(16);

        p.setUnitLimits(null, 10);       // max below 12 -> min can't exceed it
        assertThat(p.effectiveMinUnits()).isEqualTo(10);

        p.setUnitLimits(20, null);       // only min set -> max defaults to 18, but never below min
        assertThat(p.effectiveMaxUnits()).isEqualTo(20);
    }

    @Test
    void unitLimitsMustBeBetween8And22AndOrdered() {
        Preferences p = new Preferences(user);
        p.setUnitLimits(8, 22);
        assertThatThrownBy(() -> p.setUnitLimits(7, null)).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("minUnits");
        assertThatThrownBy(() -> p.setUnitLimits(null, 23)).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("maxUnits");
        assertThatThrownBy(() -> p.setUnitLimits(18, 12)).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("greater than");
        // A rejected change leaves the old values in place.
        assertThat(p.getMinUnits()).isEqualTo(8);
        assertThat(p.getMaxUnits()).isEqualTo(22);
    }

    @Test
    void preferredTimesMustBeInOrder() {
        Preferences p = new Preferences(user);
        assertThatThrownBy(() -> p.setPreferredTimes(LocalTime.of(17, 0), LocalTime.of(9, 0)))
                .isInstanceOf(IllegalArgumentException.class);
        p.setPreferredTimes(null, null);
        assertThat(p.getPreferredTimeStart()).isNull();
    }

    @Test
    void unavailableTimeOverlapsMeetingsOnTheSameDayOnly() {
        UnavailableTime busy = new UnavailableTime(DayOfWeek.TUESDAY, LocalTime.of(12, 0), LocalTime.of(13, 0));

        assertThat(busy.overlaps(new MeetingTime(DayOfWeek.TUESDAY, LocalTime.of(12, 30), LocalTime.of(13, 50), null))).isTrue();
        assertThat(busy.overlaps(new MeetingTime(DayOfWeek.THURSDAY, LocalTime.of(12, 30), LocalTime.of(13, 50), null))).isFalse();
        // Back-to-back is fine.
        assertThat(busy.overlaps(new MeetingTime(DayOfWeek.TUESDAY, LocalTime.of(13, 0), LocalTime.of(14, 0), null))).isFalse();

        assertThatThrownBy(() -> new UnavailableTime(DayOfWeek.MONDAY, LocalTime.of(10, 0), LocalTime.of(10, 0)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void planNameIsRequiredAndTrimmed() {
        Plan plan = new Plan(user, "  Spring draft  ", Term.SPRING, 2027);
        assertThat(plan.getName()).isEqualTo("Spring draft");
        assertThat(plan.isOwnedBy(user)).isTrue();
        assertThat(plan.isOwnedBy(UUID.randomUUID())).isFalse();
        assertThatThrownBy(() -> plan.setName(" ")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> plan.setName("x".repeat(65))).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void requirementNeedsAtLeastOneCourse() {
        assertThatThrownBy(() -> new Requirement(RequirementType.GE, "GE-A", 0))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
