package com.odyssey.fitnessapp.workout;

import com.odyssey.fitnessapp.common.SyncableEntity;
import com.odyssey.fitnessapp.user.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/**
 * A training plan: the user's routines in the order they are done, as a rotation (not tied to
 * weekdays). {@code routineIds} may name routines that no longer exist; readers skip them.
 */
@Entity
@Table(name = "splits")
public class Split extends SyncableEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(nullable = false)
    private String name;

    /** Catalogue template it was copied from; null = built by the user. */
    @Column(name = "template_key")
    private String templateKey;

    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(name = "routine_ids", columnDefinition = "uuid[]", nullable = false)
    private List<UUID> routineIds = List.of();

    /** The user's active split is the one activated last; null = not active. */
    @Column(name = "activated_at")
    private OffsetDateTime activatedAt;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    protected Split() {
    }

    public Split(UUID id, User user) {
        super(id);
        this.user = user;
    }

    public void update(String name, String templateKey, List<UUID> routineIds, OffsetDateTime activatedAt) {
        this.name = name;
        this.templateKey = templateKey;
        this.routineIds = List.copyOf(routineIds);
        this.activatedAt = activatedAt;
        touch();
    }

    public User getUser() {
        return user;
    }

    public String getName() {
        return name;
    }

    public String getTemplateKey() {
        return templateKey;
    }

    public List<UUID> getRoutineIds() {
        return List.copyOf(routineIds);
    }

    public OffsetDateTime getActivatedAt() {
        return activatedAt;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Split other)) return false;
        return getId() != null && getId().equals(other.getId());
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }
}
