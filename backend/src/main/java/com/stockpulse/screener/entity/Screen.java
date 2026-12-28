package com.stockpulse.screener.entity;

import com.stockpulse.common.audit.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** A set of screening conditions a user saved under a name. */
@Entity
@Table(name = "screens")
public class Screen extends AuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false, updatable = false)
    private Long userId;

    @Column(name = "name", nullable = false, length = 100)
    private String name;

    @Column(name = "description", length = 500)
    private String description;

    /** The conditions as JSON, in the format of the API. */
    @Column(name = "definition", nullable = false, columnDefinition = "text")
    private String definition;

    protected Screen() {
        // for JPA
    }

    public Screen(Long userId, String name, String description, String definition) {
        this.userId = userId;
        update(name, description, definition);
    }

    public void update(String name, String description, String definition) {
        this.name = name;
        this.description = description;
        this.definition = definition;
    }

    public Long getId() {
        return id;
    }

    public Long getUserId() {
        return userId;
    }

    public String getName() {
        return name;
    }

    public String getDescription() {
        return description;
    }

    public String getDefinition() {
        return definition;
    }
}
