/*
 *
 * Copyright (C) 2025-2026 Abdalla Bushnaq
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

package de.bushnaq.abdalla.kassandra;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assumptions.abort;

/**
 * Checks that the pictures in the README exist. Most of them are in the wiki, where they can be renamed without
 * anybody noticing it here.
 */
@Tag("UnitTest")
class ReadmePicturesTest {
    private static final Pattern PICTURE = Pattern.compile("!\\[[^]]*]\\(([^)\\s]+)[^)]*\\)|<img[^>]*\\ssrc=\"([^\"]+)\"");
    private static final String  WIKI    = "https://raw.githubusercontent.com/wiki/";

    private static List<String> findPictures() throws IOException {
        return PICTURE.matcher(Files.readString(Path.of("README.md"))).results()
                .map(match -> match.group(1) != null ? match.group(1) : match.group(2)).distinct().toList();
    }

    @Test
    void picturesOfTheRepositoryExist() throws IOException {
        List<String> missing = findPictures().stream().filter(picture -> !picture.contains("://") && !Files.exists(Path.of(picture))).toList();
        assertEquals(List.of(), missing);
    }

    @Test
    void picturesOfTheWikiExist() throws Exception {
        List<String> pictures = findPictures().stream().filter(picture -> picture.startsWith(WIKI)).toList();
        assertFalse(pictures.isEmpty(), "The README shows pictures of the wiki");
        List<String> missing = new ArrayList<>();
        try (HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build()) {
            for (String picture : pictures) {
                HttpRequest request = HttpRequest.newBuilder(URI.create(picture)).timeout(Duration.ofSeconds(20))
                        .method("HEAD", HttpRequest.BodyPublishers.noBody()).build();
                if (client.send(request, HttpResponse.BodyHandlers.discarding()).statusCode() == 404) {
                    missing.add(picture);
                }
            }
        } catch (IOException e) {
            abort("The wiki cannot be reached: " + e);
        }
        assertEquals(List.of(), missing);
    }
}
