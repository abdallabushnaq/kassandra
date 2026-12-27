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

import com.fasterxml.jackson.annotation.JsonInclude;
import de.bushnaq.abdalla.kassandra.dto.TaskMode;
import de.bushnaq.abdalla.util.DurationDeserializer;
import de.bushnaq.abdalla.util.DurationSerializer;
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
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * represents a task in a Gantt chart.
 */
@Entity
@Table(name = "tasks")
@Audited
@SQLDelete(sql = "UPDATE tasks SET deleted = true, deleted_at = CURRENT_TIMESTAMP WHERE id = ?")
@SQLRestriction("deleted = false")
@Getter
@Setter
@ToString(callSuper = false)
@EqualsAndHashCode(of = {"id"}, callSuper = false)
@BatchSize(size = 10)
@JsonInclude(JsonInclude.Include.NON_EMPTY)
public class TaskDAO {
    /** The task was added after its sprint had started. Set by the server. */
    @Column(name = "added_after_start", nullable = false, columnDefinition = "boolean default false")
    private boolean addedAfterStart;
    @Column(nullable = false)
    private boolean critical;
    @Column(nullable = false, columnDefinition = "boolean default false")
    private boolean deleted;
    @Column(name = "deleted_at")
    private OffsetDateTime deletedAt;

    @Column(nullable = true)
    @JsonSerialize(using = DurationSerializer.class)
    @JsonDeserialize(using = DurationDeserializer.class)
    private Duration duration;

    @Column(nullable = true)
    private LocalDateTime finish;

    @Id
    @Column(name = "id")
    private UUID                                        id;
    @Column(nullable = false)
    private boolean                                     impactOnCost      = true;
    @JsonSerialize(using = DurationSerializer.class)
    @JsonDeserialize(using = DurationDeserializer.class)
    private Duration                                    maxEstimate       = Duration.ZERO;
    /** For example KAS-128. Not stored, filled before the task is sent to a client. */
    @Transient
    private String                                      key;
    @Column(nullable = false)
    private boolean                                     milestone;
    @JsonSerialize(using = DurationSerializer.class)
    @JsonDeserialize(using = DurationDeserializer.class)
    private Duration                                    minEstimate       = Duration.ZERO;
    /**
     * The task that has the rest of the work, if this one was open when its sprint was closed. This one stays in the closed
     * sprint with its plan and the logged work. Set by the server.
     */
    @Column(name = "moved_to")
    private UUID                                        movedTo;
    @Column(nullable = false)
    private String                                      name;
    @Column(nullable = true)
    private String                                      notes;
    @Column(nullable = false)
    private Integer                                     orderId           = -1;
    @Column(nullable = true)
    private UUID                                        parentTaskId;
    @OneToMany(cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
    @JoinColumn(name = "task_id", referencedColumnName = "id")
    private List<RelationDAO>                           predecessors      = new ArrayList<>();
    @Column(nullable = false)
    private Float                                       progress;
    @Column(nullable = true)
    @JsonSerialize(using = DurationSerializer.class)
    @JsonDeserialize(using = DurationDeserializer.class)
    private Duration                                    remainingEstimate = Duration.ZERO;
    @Column(nullable = true)
    private UUID                                        resourceId;
    @Column(nullable = false)
    private UUID                                        sprintId;
    @Column(nullable = true)
    private LocalDateTime                               start;
    @Column(nullable = false)
    private TaskMode                                    taskMode;
    /** Unique in the product. Given by the server and never used again. It only changes when the task moves from or to the backlog. */
    @Column(name = "task_number")
    private Integer                                     taskNumber;
    @Column(nullable = false)
    private de.bushnaq.abdalla.kassandra.dto.TaskStatus taskStatus        = de.bushnaq.abdalla.kassandra.dto.TaskStatus.TODO;
    @Column(nullable = true)
    @JsonSerialize(using = DurationSerializer.class)
    @JsonDeserialize(using = DurationDeserializer.class)
    private Duration                                    timeSpent         = Duration.ZERO;

    public TaskDAO() {
        this.setId(UUID.randomUUID());
    }

}
