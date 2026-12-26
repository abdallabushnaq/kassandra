/*
 *
 * Copyright (C) 2025-2026 Abdalla Bushnaq
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *       http://www.apache.org/licenses/LICENSE-2.0
 *
 *  Unless required by applicable law or agreed to in writing, software
 *  distributed under the License is distributed on an "AS IS" BASIS,
 *  WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 *  See the License for the specific language governing permissions and
 *  limitations under the License.
 *
 */

package de.bushnaq.abdalla.kassandra.dao;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.UUID;

/**
 * Every task prefix that a product has or had. Old prefixes stay here, so that old task keys still find their task and
 * no other product can get the prefix.
 */
@Entity
@Table(name = "task_prefixes")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class TaskPrefixDAO {
    @Id
    @Column(name = "prefix", length = 5)
    private String prefix;
    @Column(name = "product_id", nullable = false)
    private UUID   productId;
}
