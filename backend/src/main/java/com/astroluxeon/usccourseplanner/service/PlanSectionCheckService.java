package com.astroluxeon.usccourseplanner.service;

import com.astroluxeon.usccourseplanner.dto.plan.PlanCheckRequest;
import com.astroluxeon.usccourseplanner.dto.plan.PlanIssue;
import com.astroluxeon.usccourseplanner.model.CourseIdentifiers;
import com.astroluxeon.usccourseplanner.model.Section;
import com.astroluxeon.usccourseplanner.model.enums.SectionType;
import com.astroluxeon.usccourseplanner.model.enums.Term;
import com.astroluxeon.usccourseplanner.repository.CourseRepository;
import com.astroluxeon.usccourseplanner.repository.SectionRepository;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Uses the same one-section-per-component rule as SectionFitter, using authoritative catalog data. */
@Service
public class PlanSectionCheckService {
    private final SectionRepository sections;
    private final CourseRepository courses;

    public PlanSectionCheckService(SectionRepository sections, CourseRepository courses) {
        this.sections = sections; this.courses = courses;
    }

    @Transactional(readOnly = true)
    public List<PlanIssue> issues(List<PlanCheckRequest.Course> selected, Term requestedTerm, Integer requestedYear) {
        List<PlanIssue> issues = new ArrayList<>();
        for (PlanCheckRequest.Course course : selected) {
            List<Section> found = new ArrayList<>();
            for (PlanCheckRequest.Section section : course.sections()) {
                try { sections.findById(Integer.parseInt(section.sectionId().trim())).ifPresent(found::add); }
                catch (NumberFormatException ignored) { /* Synthetic check-only meetings have no catalog component metadata. */ }
            }
            if (found.isEmpty() && requestedTerm == null) continue;
            String key = CourseIdentifiers.key(course.courseId());
            var catalog = courses.findByCodeIgnoreCase(key);
            if (catalog.isEmpty()) continue;
            Term term = requestedTerm != null ? requestedTerm : found.getFirst().getTerm();
            int year = requestedYear != null ? requestedYear : found.getFirst().getYear();
            if (found.size() != course.sections().size() || found.stream().anyMatch(s -> s.getTerm() != term
                    || s.getYear() != year || !CourseIdentifiers.key(s.getCourse().getCode()).equals(key))) {
                issues.add(issue(PlanIssue.Kind.INVALID_SECTION_SELECTION, course, "Choose current catalog sections for "
                        + course.courseId() + " in the selected semester."));
                continue;
            }
            Set<SectionType> expected = EnumSet.noneOf(SectionType.class);
            sections.findByCourse_CodeAndTermAndYear(catalog.get().getCode(), term, year)
                    .forEach(s -> expected.add(s.getType()));
            Set<SectionType> actual = EnumSet.noneOf(SectionType.class);
            for (Section section : found) actual.add(section.getType());
            if (expected.isEmpty()) {
                issues.add(issue(PlanIssue.Kind.INVALID_SECTION_SELECTION, course,
                        course.courseId() + " has no published sections in the selected semester."));
            } else {
                expected.removeAll(actual);
                if (!expected.isEmpty()) issues.add(issue(PlanIssue.Kind.MISSING_SECTION_COMPONENT, course,
                        course.courseId() + " still needs section selections for "
                                + String.join(", ", expected.stream().map(Enum::name).sorted().toList()) + "."));
                if (actual.size() != found.size()) issues.add(issue(PlanIssue.Kind.INVALID_SECTION_SELECTION, course,
                        "Choose only one section of each component type for " + course.courseId() + "."));
            }
        }
        return issues;
    }

    private static PlanIssue issue(PlanIssue.Kind kind, PlanCheckRequest.Course course, String message) {
        return new PlanIssue(kind.severity(), kind, List.of(course.courseId()), course.sections().stream()
                .map(PlanCheckRequest.Section::sectionId).toList(), List.of(), null, null, message);
    }
}
