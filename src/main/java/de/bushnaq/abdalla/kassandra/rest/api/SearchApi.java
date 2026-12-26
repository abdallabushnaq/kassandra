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

package de.bushnaq.abdalla.kassandra.rest.api;

import de.bushnaq.abdalla.kassandra.dto.SearchResult;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;
import java.util.UUID;

/**
 * Client for the search over all products that the user may see.
 */
@Service
public class SearchApi extends AbstractApi {

    @Autowired
    public SearchApi(RestTemplate restTemplate, JsonMapper jsonMapper) {
        super(restTemplate, jsonMapper);
    }

    /**
     * Finds products, versions, features, sprints and tasks.
     *
     * @param text     words of the name, or the key of a task
     * @param sprintId sprint that the user looks at, or null
     * @return the best results first
     */
    public List<SearchResult> search(String text, UUID sprintId) {
        ResponseEntity<SearchResult[]> response = executeWithErrorHandling(() -> restTemplate.exchange(
                getBaseUrl() + "/search?text={text}" + (sprintId == null ? "" : "&sprintId=" + sprintId),
                HttpMethod.GET,
                createHttpEntity(),
                SearchResult[].class,
                text
        ));
        return List.of(response.getBody());
    }
}
