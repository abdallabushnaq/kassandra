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

package de.bushnaq.abdalla.kassandra.service;

import de.bushnaq.abdalla.kassandra.config.DefaultEntitiesInitializer;
import de.bushnaq.abdalla.kassandra.dao.ProductDAO;
import de.bushnaq.abdalla.kassandra.dao.TaskCounterDAO;
import de.bushnaq.abdalla.kassandra.dao.TaskDAO;
import de.bushnaq.abdalla.kassandra.dao.TaskPrefixDAO;
import de.bushnaq.abdalla.kassandra.dto.TaskPrefix;
import de.bushnaq.abdalla.kassandra.repository.TaskPrefixRepository;
import de.bushnaq.abdalla.kassandra.rest.exception.UniqueConstraintViolationException;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.*;

/**
 * Gives every task a key such as KAS-128: the prefix of its product and a number that is unique in this product. A number
 * is never used again. It only changes when the task moves between the global backlog and a sprint of a product.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class TaskKeyService {
    /** The default product only contains the global backlog. */
    public static final String               BACKLOG_PREFIX = "BL";
    private final       EntityManager        entityManager;
    private final       JdbcTemplate         jdbcTemplate;
    private final       TaskPrefixRepository taskPrefixRepository;

    /**
     * Adds the tables and columns of the task keys, and the columns for closed sprints. Only needed after an old database snapshot was restored, normally
     * they are created at the start.
     */
    public void addMissingTables() {
        jdbcTemplate.execute("ALTER TABLE products ADD COLUMN IF NOT EXISTS task_prefix VARCHAR(5)");
        jdbcTemplate.execute("ALTER TABLE products_aud ADD COLUMN IF NOT EXISTS task_prefix VARCHAR(5)");
        jdbcTemplate.execute("ALTER TABLE tasks ADD COLUMN IF NOT EXISTS task_number INTEGER");
        jdbcTemplate.execute("ALTER TABLE tasks_aud ADD COLUMN IF NOT EXISTS task_number INTEGER");
        for (String suffix : List.of("", "_aud")) {
            jdbcTemplate.execute("ALTER TABLE tasks" + suffix + " ADD COLUMN IF NOT EXISTS moved_to UUID");
            jdbcTemplate.execute("ALTER TABLE tasks" + suffix + " ADD COLUMN IF NOT EXISTS added_after_start BOOLEAN DEFAULT FALSE");
            jdbcTemplate.execute("ALTER TABLE sprints" + suffix + " ADD COLUMN IF NOT EXISTS closed_at TIMESTAMP(6)");
            jdbcTemplate.execute("ALTER TABLE sprints" + suffix + " ADD COLUMN IF NOT EXISTS closing_result VARCHAR(1000)");
        }
        jdbcTemplate.execute("CREATE TABLE IF NOT EXISTS task_prefixes (prefix VARCHAR(5) NOT NULL PRIMARY KEY, product_id UUID NOT NULL)");
        jdbcTemplate.execute("CREATE TABLE IF NOT EXISTS task_counters (product_id UUID NOT NULL PRIMARY KEY, last_number INTEGER NOT NULL)");
    }

    /**
     * Gives a prefix to every product and a number to every task that has none, for example after an update from an old
     * version. Deleted ones are included, because undo can bring them back.
     */
    @Transactional
    public void assignMissingKeys() {
        entityManager.flush();
        List<Map<String, Object>> products = jdbcTemplate.queryForList(
                "SELECT id, name FROM products WHERE task_prefix IS NULL ORDER BY deleted, created, name");
        for (Map<String, Object> product : products) {
            UUID   id     = (UUID) product.get("id");
            String name   = ((String) product.get("name")).replaceAll(" \\[deleted] .*", "");
            String prefix = suggestPrefix(name);
            jdbcTemplate.update("INSERT INTO task_prefixes (prefix, product_id) VALUES (?, ?)", prefix, id);
            jdbcTemplate.update("UPDATE products SET task_prefix = ? WHERE id = ?", prefix, id);
        }
        List<Map<String, Object>> tasks = jdbcTemplate.queryForList("""
                SELECT t.id AS id, v.product_id AS product_id
                FROM tasks t JOIN sprints s ON s.id = t.sprint_id JOIN features f ON f.id = s.feature_id JOIN versions v ON v.id = f.version_id
                WHERE t.task_number IS NULL
                ORDER BY t.deleted, CASE WHEN s.start_date IS NULL THEN 1 ELSE 0 END, s.start_date, s.name, t.order_id, t.id""");
        if (tasks.isEmpty()) {
            return;
        }
        Map<UUID, Integer> lastNumbers = new HashMap<>();
        jdbcTemplate.query("SELECT product_id, last_number FROM task_counters",
                row -> {
                    lastNumbers.put(row.getObject("product_id", UUID.class), row.getInt("last_number"));
                });
        Set<UUID>      existing = Set.copyOf(lastNumbers.keySet());
        List<Object[]> numbers  = new ArrayList<>();
        for (Map<String, Object> task : tasks) {
            numbers.add(new Object[]{lastNumbers.merge((UUID) task.get("product_id"), 1, Integer::sum), task.get("id")});
        }
        jdbcTemplate.batchUpdate("UPDATE tasks SET task_number = ? WHERE id = ?", numbers);
        lastNumbers.forEach((productId, lastNumber) -> {
            if (existing.contains(productId)) {
                jdbcTemplate.update("UPDATE task_counters SET last_number = ? WHERE product_id = ?", lastNumber, productId);
            } else {
                jdbcTemplate.update("INSERT INTO task_counters (product_id, last_number) VALUES (?, ?)", productId, lastNumber);
            }
        });
        log.info("Gave a number to {} tasks", tasks.size());
    }

    /**
     * Fills the keys of tasks before they are sent to a client.
     *
     * @param tasks the tasks, they are changed
     * @return the same tasks
     */
    public <T extends Collection<TaskDAO>> T fillKeys(T tasks) {
        if (!tasks.isEmpty()) {
            Map<UUID, String> prefixes = new HashMap<>();
            taskPrefixRepository.findBySprintIdIn(tasks.stream().map(TaskDAO::getSprintId).distinct().toList())
                    .forEach(sprint -> prefixes.put(sprint.getSprintId(), sprint.getPrefix()));
            tasks.forEach(task -> task.setKey(createKey(prefixes.get(task.getSprintId()), task.getTaskNumber())));
        }
        return tasks;
    }

    /**
     * Builds the key of a task.
     *
     * @param prefix prefix of the product, may be null
     * @param number number of the task, may be null
     * @return for example KAS-128, or null if a part is missing
     */
    public static String createKey(String prefix, Integer number) {
        return prefix == null || number == null ? null : prefix + "-" + number;
    }

    /**
     * Gives a new task the next number of its product. Two users never get the same number, because the counter is locked
     * until the end of the transaction.
     *
     * @param task      the new task, a number that it already has is replaced
     * @param productId the product of the task
     */
    void assignNumber(TaskDAO task, UUID productId) {
        TaskCounterDAO counter = entityManager.find(TaskCounterDAO.class, productId, LockModeType.PESSIMISTIC_WRITE);
        if (counter == null) {
            counter = new TaskCounterDAO(productId, 0);
            entityManager.persist(counter);
        }
        counter.setLastNumber(counter.getLastNumber() + 1);
        task.setTaskNumber(counter.getLastNumber());
    }

    /**
     * Checks and reserves the prefix of a new or changed product. Without a prefix the product keeps its old one, a new
     * product gets a suggestion.
     *
     * @param product   the product, its prefix is normalized
     * @param oldPrefix the prefix so far, or null
     * @throws UniqueConstraintViolationException if another product has or had the prefix
     * @throws IllegalArgumentException           if the prefix is not made of 2 to 5 letters
     */
    void reservePrefix(ProductDAO product, String oldPrefix) {
        String prefix = TaskPrefix.normalize(product.getTaskPrefix());
        if (prefix == null) {
            prefix = oldPrefix != null ? oldPrefix : suggestPrefix(product.getName());
        }
        product.setTaskPrefix(prefix);
        if (prefix.equals(oldPrefix)) {
            return;
        }
        if (!TaskPrefix.isValid(prefix)) {
            throw new IllegalArgumentException("The task prefix must have " + TaskPrefix.MIN_LENGTH + " to " + TaskPrefix.MAX_LENGTH
                    + " letters from A to Z");
        }
        Optional<TaskPrefixDAO> reserved = taskPrefixRepository.findById(prefix);
        if (reserved.isEmpty()) {
            entityManager.persist(new TaskPrefixDAO(prefix, product.getId()));
        } else if (!reserved.get().getProductId().equals(product.getId())) {
            throw new UniqueConstraintViolationException("Product", "taskPrefix", prefix,
                    "The prefix " + prefix + " belongs to another product");
        }
    }

    /**
     * Finds a free prefix for a product name.
     *
     * @param productName the name of the product
     * @return a prefix that no product has or had
     */
    public String suggestPrefix(String productName) {
        if (DefaultEntitiesInitializer.DEFAULT_NAME.equals(productName) && !taskPrefixRepository.existsById(BACKLOG_PREFIX)) {
            return BACKLOG_PREFIX;
        }
        return TaskPrefix.suggest(productName, prefix -> BACKLOG_PREFIX.equals(prefix) || taskPrefixRepository.existsById(prefix));
    }
}
