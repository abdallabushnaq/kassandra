/*
 *
 * Copyright (C) 2025-2025 Abdalla Bushnaq
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *       http://www.apache.org/licenses/LICENSE-2.0
 *
 *   Unless required by applicable law or agreed to in writing, software
 *  distributed under the License is distributed on an "AS IS" BASIS,
 *  WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 *  See the License for the specific language governing permissions and
 *  limitations under the License.
 *
 */

package de.bushnaq.abdalla.kassandra.dao;

import de.bushnaq.abdalla.kassandra.dto.Status;
import de.bushnaq.abdalla.util.DurationDeserializer;
import de.bushnaq.abdalla.util.DurationSerializer;
import io.swagger.v3.oas.annotations.Hidden;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.persistence.*;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;
import org.hibernate.annotations.BatchSize;
import org.hibernate.annotations.SQLDelete;
import org.hibernate.annotations.SQLRestriction;
import org.hibernate.envers.Audited;
import tools.jackson.databind.annotation.JsonDeserialize;
import tools.jackson.databind.annotation.JsonSerialize;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.UUID;
import java.time.OffsetDateTime;

@Entity
@Table(
        name = "sprints",
        uniqueConstraints = @UniqueConstraint(columnNames = {"featureId", "name"})
)
@Audited
@SQLDelete(sql = "UPDATE sprints SET deleted = true, deleted_at = CURRENT_TIMESTAMP, name = CONCAT(name, ' [deleted] ', id) WHERE id = ?")
@SQLRestriction("deleted = false")
@Getter
@Setter
@ToString(callSuper = true)
@EqualsAndHashCode(of = {"id"}, callSuper = false)
@BatchSize(size = 10)
@Hidden
@Schema(hidden = true)
public class SprintDAO extends AbstractTimeAwareDAO {
    /** Set when the sprint is closed, null if it was never closed or is open again. */
    @Column(name = "closed_at")
    private LocalDateTime closedAt;
    /** One sentence about the result, written when the sprint is closed. */
    @Column(name = "closing_result", length = 1000)
    private String        closingResult;
    @Column(nullable = false, columnDefinition = "boolean default false")
    private boolean deleted;
    @Column(name = "deleted_at")
    private OffsetDateTime deletedAt;
    @Column(name = "dark_avatar_hash", length = 16)
    private String        darkAvatarHash;
    @Column(name = "dark_header_hash", length = 16)
    private String        darkHeaderHash;
    @Column(name = "end_date", nullable = true)  // renamed from 'end' as it is reserved in H2 databases
    private LocalDateTime end;
    @Column(nullable = false)
    private UUID          featureId;
    @Id
    @Column(name = "id")
    private UUID          id;
    @Column(name = "light_avatar_hash", length = 16)
    private String        lightAvatarHash;
    @Column(name = "light_header_hash", length = 16)
    private String        lightHeaderHash;
    @Column(nullable = false)
    private String        name;
    @JsonSerialize(using = DurationSerializer.class)
    @JsonDeserialize(using = DurationDeserializer.class)
    @Column(nullable = true)
    private Duration      originalEstimation = Duration.ZERO;
    private LocalDateTime releaseDate;//calculated from the task work, worklogs and remaining work
    @JsonSerialize(using = DurationSerializer.class)
    @JsonDeserialize(using = DurationDeserializer.class)
    @Column(nullable = true)
    private Duration      remaining          = Duration.ZERO;
    @Column(name = "start_date", nullable = true)  // renamed from 'start'
    private LocalDateTime start;
    @Column(nullable = false)
    private Status        status;
    @Column(nullable = true)
    private UUID          userId;
    @JsonSerialize(using = DurationSerializer.class)
    @JsonDeserialize(using = DurationDeserializer.class)
    @Column(nullable = true)
    private Duration      worked             = Duration.ZERO;

    public SprintDAO() {
        setId(UUID.randomUUID());
    }
}
