package com.astroluxeon.usccourseplanner.model;

import com.astroluxeon.usccourseplanner.model.enums.Term;
import jakarta.persistence.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.SqlTypes;

import java.time.LocalDateTime;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;
import java.util.Collection;

/**
 * Represents a student's selected sections for one term, e.g. "Spring 2027 draft".
 * A user can save several plans for the same term.
 *
 * Removing a section from a plan only deletes the plan_sections link; the
 * section itself stays in the catalog.
 */
@Entity
@Table(name = "plans")
public class Plan {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "user_id", length = 36, nullable = false, updatable = false)
    private UUID userId;

    @Column(nullable = false, length = 64)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private Term term;

    @Column(name = "term_year", nullable = false)
    private int year;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @Column(name = "needs_review", nullable = false)
    private boolean needsReview;

    @ManyToMany
    @JoinTable(name = "plan_sections",
            joinColumns = @JoinColumn(name = "plan_id"),
            inverseJoinColumns = @JoinColumn(name = "section_id"))
    private Set<Section> sections = new LinkedHashSet<>();

    protected Plan() {}

    public Plan(UUID userId, String name, Term term, int year) {
        if (userId == null) throw new IllegalArgumentException("userId is required");
        if (term == null) throw new IllegalArgumentException("term is required");
        this.userId = userId;
        this.term = term;
        this.year = year;
        setName(name);
    }

    public void addSection(Section section) { sections.add(section); }

    public boolean removeSection(Section section) { return sections.remove(section); }

    public boolean removeSection(Integer sectionId) {
        boolean changed = sections.removeIf(s -> s.getId().equals(sectionId));
        if (changed) touch();
        return changed;
    }

    /**
     * Total units, counting each course once (a lecture and its lab are one course).
     */
    public int totalUnits() {
        return sections.stream()
                .map(Section::getCourse)
                .distinct()
                .mapToInt(Course::getUnits)
                .sum();
    }

    public boolean isOwnedBy(UUID user) { return userId.equals(user); }

    /** A catalog update changed or removed one of this plan's selected sections. */
    public void markForReview() { needsReview = true; touch(); }

    public boolean isNeedsReview() { return needsReview; }

    public void clearReview() { needsReview = false; }

    public void replace(String name, Term term, int year, Collection<Section> selected) {
        if (term == null) throw new IllegalArgumentException("term is required");
        if (selected.stream().anyMatch(s -> s.getTerm() != term || s.getYear() != year)) {
            throw new IllegalArgumentException("Every selected section must belong to the plan's term and year");
        }
        setName(name);
        this.term = term;
        this.year = year;
        sections.clear();
        sections.addAll(selected);
        touch();
    }

    private void touch() { updatedAt = LocalDateTime.now(java.time.Clock.systemUTC()); }

    public Long getId() { return id; }
    public UUID getUserId() { return userId; }
    public String getName() { return name; }
    public void setName(String name) {
        if (name == null || name.isBlank()) throw new IllegalArgumentException("name is required");
        if (name.trim().length() > 64) throw new IllegalArgumentException("name must be at most 64 characters");
        this.name = name.trim();
    }
    public Term getTerm() { return term; }
    public int getYear() { return year; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public Set<Section> getSections() { return sections; }
}
