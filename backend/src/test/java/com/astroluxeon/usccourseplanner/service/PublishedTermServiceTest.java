package com.astroluxeon.usccourseplanner.service;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import com.astroluxeon.usccourseplanner.model.enums.Term;
import com.astroluxeon.usccourseplanner.repository.SectionRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import org.junit.jupiter.api.Test;

class PublishedTermServiceTest {
    private final SectionRepository sections = mock(SectionRepository.class);
    private PublishedTermService service(String date) {
        return new PublishedTermService(sections, Clock.fixed(Instant.parse(date), ZoneId.of("America/Los_Angeles")));
    }

    @Test void offersCurrentAndNextOnlyWhenSectionDataExists() {
        given(sections.countByTermAndYear(Term.FALL, 2026)).willReturn(12L);
        given(sections.countByTermAndYear(Term.SPRING, 2027)).willReturn(24L);
        given(sections.countByTermAndYear(Term.FALL, 2027)).willReturn(99L);
        var service = service("2026-12-02T20:00:00Z");
        assertThat(service.available()).extracting(t -> t.termCode()).containsExactly(20263, 20271);
        assertThatThrownBy(() -> service.requireAvailable(20273)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test void unpublishedNextSemesterAndOldSectionsAreNotSelectable() {
        given(sections.countByTermAndYear(Term.FALL, 2026)).willReturn(12L);
        var service = service("2026-12-02T20:00:00Z");
        assertThat(service.available()).extracting(t -> t.termCode()).containsExactly(20263);
        assertThatThrownBy(() -> service.requireAvailable(20271)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.requireAvailable(20261)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test void noDataDoesNotInventASemester() {
        assertThat(service("2026-12-02T20:00:00Z").available()).isEmpty();
    }

    @Test void followsLosAngelesDateAcrossTheNewYear() {
        given(sections.countByTermAndYear(Term.FALL, 2026)).willReturn(12L);
        given(sections.countByTermAndYear(Term.SPRING, 2027)).willReturn(24L);
        assertThat(service("2027-01-01T07:30:00Z").available()).extracting(t -> t.termCode()).containsExactly(20263, 20271);
        assertThat(service("2027-01-01T09:00:00Z").available()).extracting(t -> t.termCode()).containsExactly(20271);
    }

    @Test void academicTermOverrideHandlesActualSessionBoundaries() {
        given(sections.countByTermAndYear(Term.SUMMER, 2027)).willReturn(12L);
        given(sections.countByTermAndYear(Term.FALL, 2027)).willReturn(24L);
        var service = new PublishedTermService(sections,
                Clock.fixed(Instant.parse("2027-05-25T20:00:00Z"), ZoneId.of("America/Los_Angeles")), 20272);
        assertThat(service.available()).extracting(t -> t.termCode()).containsExactly(20272, 20273);
    }
}
