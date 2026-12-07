package com.odyssey.fitnessapp.progress;

import com.odyssey.fitnessapp.common.SyncableEntity;
import com.odyssey.fitnessapp.user.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;

/**
 * A progress photo's metadata. The JPEG is stored by {@link PhotoStorage}; until it is uploaded
 * {@link #hasContent()} is false. Content is immutable: a different picture is a new photo.
 */
@Entity
@Table(name = "progress_photos")
public class ProgressPhoto extends SyncableEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false, updatable = false)
    private User user;

    @Column(name = "taken_on", nullable = false)
    private LocalDate takenOn;

    @Column(nullable = false, length = 10)
    private Pose pose;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "content_sha256", length = 64)
    private String contentSha256;

    @Column(name = "content_size")
    private Integer contentSize;

    protected ProgressPhoto() {
    }

    public ProgressPhoto(UUID id, User user) {
        super(id);
        this.user = Objects.requireNonNull(user, "user");
    }

    public void update(LocalDate takenOn, Pose pose) {
        this.takenOn = Objects.requireNonNull(takenOn, "takenOn");
        this.pose = Objects.requireNonNull(pose, "pose");
    }

    /** Records the uploaded content; uploading the very same bytes again is a no-op. */
    void attachContent(String sha256, int size) {
        if (hasContent()) {
            if (!contentSha256.equals(sha256)) {
                throw new IllegalStateException("This photo already has different content");
            }
            return;
        }
        this.contentSha256 = sha256;
        this.contentSize = size;
        // The row is now dirty, so updated_at moves: other devices' next pull shows hasContent.
    }

    public boolean hasContent() {
        return contentSha256 != null;
    }

    public User getUser() {
        return user;
    }

    public LocalDate getTakenOn() {
        return takenOn;
    }

    public Pose getPose() {
        return pose;
    }

    public String getContentSha256() {
        return contentSha256;
    }

    public Integer getContentSize() {
        return contentSize;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof ProgressPhoto other)) return false;
        return getId() != null && getId().equals(other.getId());
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }
}
