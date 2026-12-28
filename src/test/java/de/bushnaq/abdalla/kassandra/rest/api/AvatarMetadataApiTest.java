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

package de.bushnaq.abdalla.kassandra.rest.api;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.dom.Element;
import de.bushnaq.abdalla.kassandra.ai.stablediffusion.AvatarService;
import de.bushnaq.abdalla.kassandra.ai.stablediffusion.CacheAwareAvatarService;
import de.bushnaq.abdalla.kassandra.ai.stablediffusion.GeneratedImageResult;
import de.bushnaq.abdalla.kassandra.ai.stablediffusion.StableDiffusionConfig;
import de.bushnaq.abdalla.kassandra.ai.stablediffusion.StableDiffusionException;
import de.bushnaq.abdalla.kassandra.ai.stablediffusion.StableDiffusionService;
import de.bushnaq.abdalla.kassandra.dto.AvatarUpdateRequest;
import de.bushnaq.abdalla.kassandra.dto.Feature;
import de.bushnaq.abdalla.kassandra.dto.Product;
import de.bushnaq.abdalla.kassandra.dto.Sprint;
import de.bushnaq.abdalla.kassandra.dto.User;
import de.bushnaq.abdalla.kassandra.dto.Version;
import de.bushnaq.abdalla.kassandra.dto.util.AvatarPrompt;
import de.bushnaq.abdalla.kassandra.dto.util.IconPrompt;
import de.bushnaq.abdalla.kassandra.ui.dialog.ImagePromptDialog;
import de.bushnaq.abdalla.kassandra.util.AbstractTestUtil;
import de.bushnaq.abdalla.kassandra.util.PersistingEntityGenerator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInfo;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.util.ReflectionTestUtils;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * Covers image metadata persistence, runtime prompt composition and shared editor acceptance.
 */
@Tag("UnitTest")
@ActiveProfiles("test")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureTestRestTemplate
@AutoConfigureMockMvc
@WithMockUser(username = "admin-user", roles = "ADMIN")
public class AvatarMetadataApiTest extends AbstractTestUtil {
    @Autowired
    private AvatarService avatarService;
    @Autowired
    private PersistingEntityGenerator peg;

    @Override
    @BeforeEach
    protected void beforeEach(TestInfo testInfo) {
        super.beforeEach(testInfo);
        peg.init();
    }

    @ParameterizedTest
    @ValueSource(strings = {"product", "feature", "sprint", "user"})
    void metadataRoundTripsAndPartialUpdatesPreserveImages(String entity) {
        Consumer<AvatarUpdateRequest> update;
        Supplier<AvatarUpdateRequest> read;
        if ("user".equals(entity)) {
            User user = peg.addRandomUser(LocalDate.of(2026, 1, 1));
            update = request -> peg.userApi.updateAvatarFull(user.getId(), request);
            read   = () -> peg.userApi.getAvatarFull(user.getId());
        } else {
            Product product = peg.addProduct("Image metadata product");
            if ("product".equals(entity)) {
                update = request -> peg.productApi.updateAvatarFull(product.getId(), request);
                read   = () -> peg.productApi.getAvatarFull(product.getId());
            } else {
                Version version = peg.addVersion(product, "1.0");
                Feature feature = peg.addFeature(version, "Image metadata feature");
                if ("feature".equals(entity)) {
                    update = request -> peg.featureApi.updateAvatarFull(feature.getId(), request);
                    read   = () -> peg.featureApi.getAvatarFull(feature.getId());
                } else {
                    Sprint sprint = peg.addSprint(feature, "Image metadata sprint");
                    update = request -> peg.sprintApi.updateAvatarFull(sprint.getId(), request);
                    read   = () -> peg.sprintApi.getAvatarFull(sprint.getId());
                }
            }
        }
        AvatarUpdateRequest original = read.get();
        assertFalse(original.getAvatarPrompt().contains(AvatarService.LIGHT_PROMPT_SUFFIX));
        assertFalse(original.getAvatarPrompt().contains(AvatarService.DARK_PROMPT_SUFFIX));

        AvatarUpdateRequest request = new AvatarUpdateRequest();
        request.setAvatarPrompt("A golden compass");
        request.setNegativePrompt("text, blur");
        update.accept(request);
        AvatarUpdateRequest stored = read.get();
        assertEquals(request.getAvatarPrompt(), stored.getAvatarPrompt());
        assertEquals(request.getNegativePrompt(), stored.getNegativePrompt());
        assertImagesEqual(original, stored);

        AvatarUpdateRequest partial = new AvatarUpdateRequest();
        partial.setNegativePrompt("");
        update.accept(partial);
        AvatarUpdateRequest patched = read.get();
        assertEquals("", patched.getNegativePrompt());
        assertEquals(request.getAvatarPrompt(), patched.getAvatarPrompt());
        assertImagesEqual(original, patched);
    }

    @Test
    void jsonContainsOnlySharedMetadata() {
        AvatarUpdateRequest request = new AvatarUpdateRequest();
        request.setAvatarPrompt("Compass");
        request.setNegativePrompt("text");
        JsonMapper mapper = JsonMapper.builder().build();
        String     json   = mapper.writeValueAsString(request);
        var        node   = mapper.readTree(json);
        assertFalse(node.has("lightAvatarPrompt"));
        assertFalse(node.has("darkAvatarPrompt"));
        assertFalse(node.has("lightAvatarNegativePrompt"));
        assertFalse(node.has("darkAvatarNegativePrompt"));
        assertEquals(request, mapper.readValue(json, AvatarUpdateRequest.class));
    }

    @Test
    void serviceComposesThemeOnlyAtGeneration() throws Exception {
        StableDiffusionService diffusion = mock(StableDiffusionService.class);
        when(diffusion.isAvailable()).thenReturn(true);
        GeneratedImageResult avatar = new GeneratedImageResult(new byte[]{1}, "composed", new byte[]{2}, 42L);
        when(diffusion.text2ImgWithOriginal(anyString(), anyString(), anyInt(), isNull(), anyLong(), anyDouble())).thenReturn(avatar);
        StableDiffusionConfig config  = new StableDiffusionConfig();
        AvatarService         service = avatarService(diffusion, config);

        service.generateLightAvatar("Compass", "text", null);
        service.generateDarkAvatar("Compass", "text", avatar, null);
        verify(diffusion).text2ImgWithOriginal("Compass" + AvatarService.LIGHT_PROMPT_SUFFIX, "text",
                config.getAvatarOutputSize(), null, -1L, config.getCfgScale());
        verify(diffusion).text2ImgWithOriginal("Compass" + AvatarService.DARK_PROMPT_SUFFIX, "text",
                config.getAvatarOutputSize(), null, 42L, config.getCfgScale());

        service.generateLightAvatarWithFallback("Compass", "text", "cube", null, 17L);
        verify(diffusion).text2ImgWithOriginal("Compass" + AvatarService.LIGHT_PROMPT_SUFFIX, "text",
                config.getAvatarOutputSize(), null, 17L, config.getCfgScale());
    }

    @Test
    void fallbackRetainsRequestedPrompt() {
        StableDiffusionService diffusion = mock(StableDiffusionService.class);
        StableDiffusionConfig  config    = new StableDiffusionConfig();
        when(diffusion.generateDefaultLightAvatar("cube", config.getAvatarLightBackgroundColor()))
                .thenReturn(new GeneratedImageResult(new byte[]{1}, "placeholder", new byte[]{2}));
        AvatarService        service = avatarService(diffusion, config);
        GeneratedImageResult avatar  = service.generateLightAvatarWithFallback("Compass", "text", "cube", null);
        assertEquals("Compass" + AvatarService.LIGHT_PROMPT_SUFFIX, avatar.getPrompt());
        assertEquals("text", avatar.getNegativePrompt());
    }

    @Test
    void dialogAcceptsSharedEditsWithoutRegenerationAndRestoresThem() {
        StableDiffusionService diffusion = mock(StableDiffusionService.class);
        when(diffusion.isAvailable()).thenReturn(true);
        AvatarService       service = avatarService(diffusion, new StableDiffusionConfig());
        AvatarUpdateRequest initial = new AvatarUpdateRequest();
        initial.setAvatarPrompt("Compass");
        initial.setNegativePrompt("text");
        initial.setLightAvatarImage(new byte[]{1});
        initial.setLightAvatarImageOriginal(new byte[]{2});
        initial.setDarkAvatarImage(new byte[]{3});
        initial.setDarkAvatarImageOriginal(new byte[]{4});
        AtomicReference<AvatarUpdateRequest> accepted = new AtomicReference<>();
        ImagePromptDialog                    dialog   = new ImagePromptDialog(service, diffusion, initial, "Compass", "cube", accepted::set);
        component(dialog, ImagePromptDialog.ID_AVATAR_PROMPT_FIELD, TextArea.class).setValue("Edited compass");
        component(dialog, ImagePromptDialog.ID_NEGATIVE_PROMPT_FIELD, TextArea.class).setValue("");
        component(dialog, ImagePromptDialog.ID_ACCEPT_BUTTON, Button.class).click();

        AvatarUpdateRequest request = accepted.get();
        assertNotNull(request);
        assertEquals("Edited compass", request.getAvatarPrompt());
        assertEquals("", request.getNegativePrompt());
        assertImagesEqual(initial, request);
        assertEquals("Compass", initial.getAvatarPrompt());
        assertEquals("text", initial.getNegativePrompt());
        ImagePromptDialog reopened = new ImagePromptDialog(service, diffusion, request, "cube", accepted::set);
        assertEquals("Edited compass", component(reopened, ImagePromptDialog.ID_AVATAR_PROMPT_FIELD, TextArea.class).getValue());
        assertEquals("", component(reopened, ImagePromptDialog.ID_NEGATIVE_PROMPT_FIELD, TextArea.class).getValue());
        verify(diffusion, times(2)).isAvailable();
        verifyNoMoreInteractions(diffusion);
    }

    @Test
    void dialogCanAcceptMetadataWithoutImages() {
        StableDiffusionService diffusion = mock(StableDiffusionService.class);
        when(diffusion.isAvailable()).thenReturn(true);
        AvatarUpdateRequest initial = new AvatarUpdateRequest();
        initial.setAvatarPrompt(AvatarPrompt.getDefaultAvatarPrompt("Developer"));
        initial.setNegativePrompt(AvatarPrompt.getDefaultAvatarNegativePrompt());
        AtomicReference<AvatarUpdateRequest> accepted = new AtomicReference<>();
        ImagePromptDialog dialog = new ImagePromptDialog(avatarService(diffusion, new StableDiffusionConfig()), diffusion,
                initial, "user", accepted::set);
        component(dialog, ImagePromptDialog.ID_AVATAR_PROMPT_FIELD, TextArea.class).setValue("Updated portrait");
        component(dialog, ImagePromptDialog.ID_ACCEPT_BUTTON, Button.class).click();
        assertEquals("Updated portrait", accepted.get().getAvatarPrompt());
        assertNull(accepted.get().getLightAvatarImage());
    }

    @Test
    void defaultsAreThemeIndependent() {
        assertFalse(AvatarPrompt.getDefaultAvatarPrompt("Developer").contains(AvatarService.LIGHT_PROMPT_SUFFIX));
        assertFalse(IconPrompt.getDefaultAvatarPrompt("Product").contains(AvatarService.DARK_PROMPT_SUFFIX));
    }

    @Test
    void testContextInjectsCacheAwareAvatarService() {
        assertInstanceOf(CacheAwareAvatarService.class, avatarService);
        assertSame(avatarService, ReflectionTestUtils.getField(peg, "avatarService"));
        assertEquals(Path.of("cache", "stable-diffusion"), ReflectionTestUtils.getField(avatarService, "cacheDirectory"));
    }

    @Test
    void cachePersistsResultsAndSeparatesAvatarParameters(@TempDir Path directory) throws Exception {
        StableDiffusionService diffusion = mock(StableDiffusionService.class);
        StableDiffusionConfig config = new StableDiffusionConfig();
        when(diffusion.isAvailable()).thenReturn(true);
        when(diffusion.text2ImgWithOriginal(anyString(), nullable(String.class), anyInt(), isNull(), anyLong(), anyDouble()))
                .thenAnswer(invocation -> {
                    long seed = invocation.getArgument(4);
                    GeneratedImageResult result = new GeneratedImageResult(new byte[]{1, 2}, invocation.getArgument(0),
                            new byte[]{3, 4}, seed < 0 ? 42L : seed);
                    String negative = invocation.getArgument(1);
                    result.setNegativePrompt(negative == null || negative.isBlank() ? StableDiffusionService.NEGATIVE_PROMPT : negative);
                    return result;
                });
        CacheAwareAvatarService first = cachedAvatarService(directory, diffusion, config);
        CacheAwareAvatarService second = cachedAvatarService(directory, diffusion, config);
        StableDiffusionService.setEnabled(true);
        try {
            GeneratedImageResult original = first.generateLightAvatar("Christopher Paul", "Compass", "text", null, null);
            first.generateDarkAvatar("Christopher Paul", "Compass", "text", original, null);
            when(diffusion.isAvailable()).thenReturn(false);
            StableDiffusionService.setEnabled(false);
            GeneratedImageResult cached = second.generateLightAvatar("Christopher Paul", "Compass", "text", null, null);
            GeneratedImageResult cachedDark = second.generateDarkAvatar("Christopher Paul", "Compass", "text", cached, null);
            StableDiffusionService.setEnabled(true);
            assertEquals(original, cached);
            assertEquals(42L, cachedDark.getSeed());
            assertEquals(42L, cached.getSeed());
            assertArrayEquals(new byte[]{1, 2}, cached.getOriginalImage());
            assertArrayEquals(new byte[]{3, 4}, cached.getResizedImage());
            assertEquals("Compass" + AvatarService.LIGHT_PROMPT_SUFFIX, cached.getPrompt());
            assertEquals("Compass" + AvatarService.DARK_PROMPT_SUFFIX, cachedDark.getPrompt());
            assertEquals("text", cached.getNegativePrompt());
            Path entryDirectory = directory.resolve("Christopher Paul");
            Path lightMetadata;
            try (Stream<Path> files = Files.list(entryDirectory)) {
                lightMetadata = files.filter(path -> path.getFileName().toString().endsWith("-light.json")).findFirst().orElseThrow();
            }
            String hash = lightMetadata.getFileName().toString().replace("-light.json", "");
            Path darkMetadata = entryDirectory.resolve(hash + "-dark.json");
            String metadata = Files.readString(lightMetadata);
            assertTrue(metadata.contains("\n  \"generationParameters\""));
            assertTrue(metadata.contains("\"generationParameters\""));
            assertTrue(metadata.contains("\"originalImageFile\""));
            assertTrue(metadata.contains("\"modelName\""));
            assertTrue(metadata.contains("\"prompt\""));
            assertFalse(metadata.contains("AQI="));
            assertTrue(Files.isRegularFile(darkMetadata));
            assertArrayEquals(new byte[]{1, 2}, Files.readAllBytes(entryDirectory.resolve(hash + "-light-full.png")));
            assertArrayEquals(new byte[]{3, 4}, Files.readAllBytes(entryDirectory.resolve(hash + "-light-small.png")));
            assertArrayEquals(new byte[]{1, 2}, Files.readAllBytes(entryDirectory.resolve(hash + "-dark-full.png")));
            assertArrayEquals(new byte[]{3, 4}, Files.readAllBytes(entryDirectory.resolve(hash + "-dark-small.png")));
            try (Stream<Path> files = Files.list(directory)) {
                assertEquals(1, files.count());
            }
            try (Stream<Path> files = Files.list(entryDirectory)) {
                assertEquals(7, files.count());
            }
            when(diffusion.isAvailable()).thenReturn(true);
            second.generateLightAvatar("Christopher Paul", "Other", "text", null, null);
            second.generateLightAvatar("Christopher Paul", "Compass", "letters", null, null);
            GeneratedImageResult seededLight = second.generateLightAvatar("Christopher Paul", "Compass", "text", null, 1L);
            assertFalse(Files.exists(darkMetadata));
            GeneratedImageResult seededDark = second.generateDarkAvatar("Christopher Paul", "Compass", "text", seededLight, null);
            assertEquals(1L, seededDark.getSeed());
            config.setAvatarOutputSize(config.getAvatarOutputSize() + 1);
            second.generateLightAvatar("Christopher Paul", "Compass", "text", null, null);
            config.setGenerationSize(config.getGenerationSize() + 1);
            second.generateLightAvatar("Christopher Paul", "Compass", "text", null, null);
            config.setModelName("another-model");
            second.generateLightAvatar("Christopher Paul", "Compass", "text", null, null);
            config.setDefaultSampler("another-sampler");
            second.generateLightAvatar("Christopher Paul", "Compass", "text", null, null);
            config.setDefaultSteps(config.getDefaultSteps() + 1);
            second.generateLightAvatar("Christopher Paul", "Compass", "text", null, null);
            config.setCfgScale(config.getCfgScale() + 1);
            second.generateLightAvatar("Christopher Paul", "Compass", "text", null, null);
            config.setApiUrl("http://another-host");
            second.generateLightAvatar("Compass", "text", null);
            GeneratedImageResult defaultNegative = second.generateLightAvatar("No negative", null, null);
            assertEquals(defaultNegative, second.generateLightAvatar("No negative", " ", null));
            verify(diffusion, times(14)).text2ImgWithOriginal(anyString(), nullable(String.class), anyInt(), isNull(), anyLong(), anyDouble());
            verify(diffusion).text2ImgWithOriginal(eq("Compass" + AvatarService.DARK_PROMPT_SUFFIX), eq("text"),
                    anyInt(), isNull(), eq(1L), anyDouble());
        } finally {
            StableDiffusionService.setEnabled(false);
        }
    }

    @Test
    void cacheDoesNotStoreFallbacksAndRejectsCorruptEntries(@TempDir Path directory) throws Exception {
        StableDiffusionService diffusion = mock(StableDiffusionService.class);
        StableDiffusionConfig config = new StableDiffusionConfig();
        when(diffusion.generateDefaultLightAvatar(anyString(), anyString()))
                .thenReturn(new GeneratedImageResult(new byte[]{8}, "fallback", new byte[]{9}));
        CacheAwareAvatarService service = cachedAvatarService(directory, diffusion, config);
        StableDiffusionService.setEnabled(false);
        try {
            GeneratedImageResult fallback = service.generateLightAvatarWithFallback("Compass", "text", "cube", null);
            assertArrayEquals(new byte[]{9}, fallback.getResizedImage());
            try (Stream<Path> files = Files.walk(directory)) {
                assertEquals(0, files.filter(path -> path.getFileName().toString().endsWith(".json")).count());
            }
            when(diffusion.isAvailable()).thenReturn(true);
            when(diffusion.text2ImgWithOriginal(anyString(), anyString(), anyInt(), isNull(), anyLong(), anyDouble()))
                    .thenThrow(new StableDiffusionException("generation failed"));
            StableDiffusionService.setEnabled(true);
            assertArrayEquals(new byte[]{9}, service.generateLightAvatarWithFallback("Compass", "text", "cube", null).getResizedImage());
            try (Stream<Path> files = Files.walk(directory)) {
                assertEquals(0, files.filter(path -> path.getFileName().toString().endsWith(".json")).count());
            }
            doReturn(new GeneratedImageResult(new byte[]{1}, "generated", new byte[]{2}, 42))
                    .when(diffusion).text2ImgWithOriginal(anyString(), anyString(), anyInt(), isNull(), anyLong(), anyDouble());
            service.generateLightAvatar("Compass", "text", null);
            StableDiffusionService.setEnabled(false);
            when(diffusion.isAvailable()).thenReturn(false);
            assertArrayEquals(new byte[]{1}, service.generateLightAvatar("Compass", "text", null).getOriginalImage());
            assertThrows(StableDiffusionException.class, () -> service.generateLightAvatar("Uncached", "text", null));
            StableDiffusionService.setEnabled(true);
            Path entry;
            try (Stream<Path> files = Files.walk(directory)) {
                entry = files.filter(path -> path.getFileName().toString().endsWith("-light.json")).findFirst().orElseThrow();
            }
            Files.writeString(entry, "not json");
            IllegalStateException error = assertThrows(IllegalStateException.class, () -> service.generateLightAvatar("Compass", "text", null));
            assertTrue(error.getMessage().contains(entry.toString()));
        } finally {
            StableDiffusionService.setEnabled(false);
        }
    }

    /**
     * A new description needs a new image. Until it is there, the old one stays, and no empty folder is created.
     */
    @Test
    void cacheKeepsTheOldImageUntilThereIsANewOne(@TempDir Path directory) throws Exception {
        StableDiffusionService diffusion = mock(StableDiffusionService.class);
        CacheAwareAvatarService service = cachedAvatarService(directory, diffusion, new StableDiffusionConfig());
        when(diffusion.isAvailable()).thenReturn(true);
        when(diffusion.text2ImgWithOriginal(anyString(), anyString(), anyInt(), isNull(), anyLong(), anyDouble()))
                .thenReturn(new GeneratedImageResult(new byte[]{1}, "generated", new byte[]{2}, 42));
        StableDiffusionService.setEnabled(true);
        try {
            service.generateLightAvatar("Compass", "old text", "blur", null, 7L);
            List<Path> old = filesWithPrefix(directory.resolve("Compass"), "avatar-");
            assertFalse(old.isEmpty());

            when(diffusion.text2ImgWithOriginal(anyString(), anyString(), anyInt(), isNull(), anyLong(), anyDouble()))
                    .thenThrow(new StableDiffusionException("not running"));
            assertThrows(StableDiffusionException.class, () -> service.generateLightAvatar("Compass", "new text", "blur", null, 7L));
            assertThrows(StableDiffusionException.class, () -> service.generateLightAvatar("Anchor", "new text", "blur", null, 7L));
            assertEquals(old, filesWithPrefix(directory.resolve("Compass"), "avatar-"));
            assertFalse(Files.exists(directory.resolve("Anchor")));
        } finally {
            StableDiffusionService.setEnabled(false);
        }
    }

    @Test
    void cacheSurfacesStorageErrors(@TempDir Path directory) throws Exception {
        Path notDirectory = Files.createFile(directory.resolve("not-a-directory"));
        StableDiffusionService diffusion = mock(StableDiffusionService.class);
        CacheAwareAvatarService service = cachedAvatarService(notDirectory, diffusion, new StableDiffusionConfig());
        StableDiffusionService.setEnabled(true);
        try {
            IllegalStateException error = assertThrows(IllegalStateException.class,
                    () -> service.generateLightAvatarWithFallback("Compass", "text", "cube", null));
            assertTrue(error.getMessage().contains(notDirectory.toString()));
            assertNotNull(error.getCause());
            verifyNoInteractions(diffusion);
        } finally {
            StableDiffusionService.setEnabled(false);
        }
    }

    @Test
    void concurrentRequestsGenerateOnlyOnce(@TempDir Path directory) throws Exception {
        StableDiffusionService diffusion = mock(StableDiffusionService.class);
        StableDiffusionConfig config = new StableDiffusionConfig();
        when(diffusion.isAvailable()).thenReturn(true);
        when(diffusion.text2ImgWithOriginal(anyString(), anyString(), anyInt(), isNull(), anyLong(), anyDouble()))
                .thenReturn(new GeneratedImageResult(new byte[]{1}, "generated", new byte[]{2}, 42));
        CacheAwareAvatarService first = cachedAvatarService(directory, diffusion, config);
        CacheAwareAvatarService second = cachedAvatarService(directory, diffusion, config);
        StableDiffusionService.setEnabled(true);
        try (ExecutorService executor = Executors.newFixedThreadPool(8)) {
            List<Future<GeneratedImageResult>> results = new ArrayList<>();
            for (int i = 0; i < 16; i++) {
                CacheAwareAvatarService service = i % 2 == 0 ? first : second;
                results.add(executor.submit(() -> service.generateLightAvatar("Compass", "text", null)));
            }
            for (Future<GeneratedImageResult> result : results) {
                assertEquals(42L, result.get().getSeed());
            }
            verify(diffusion, times(1)).text2ImgWithOriginal(anyString(), anyString(), anyInt(), isNull(), anyLong(), anyDouble());
        } finally {
            StableDiffusionService.setEnabled(false);
        }
    }

    private CacheAwareAvatarService cachedAvatarService(Path directory, StableDiffusionService diffusion, StableDiffusionConfig config) {
        CacheAwareAvatarService service = new CacheAwareAvatarService(directory);
        ReflectionTestUtils.setField(service, "stableDiffusionService", diffusion);
        ReflectionTestUtils.setField(service, "config", config);
        return service;
    }

    private AvatarService avatarService(StableDiffusionService diffusion, StableDiffusionConfig config) {
        AvatarService service = new AvatarService();
        ReflectionTestUtils.setField(service, "stableDiffusionService", diffusion);
        ReflectionTestUtils.setField(service, "config", config);
        return service;
    }

    private List<Path> filesWithPrefix(Path directory, String prefix) throws IOException {
        try (Stream<Path> files = Files.list(directory)) {
            return files.filter(path -> path.getFileName().toString().startsWith(prefix)).toList();
        }
    }

    private void assertImagesEqual(AvatarUpdateRequest expected, AvatarUpdateRequest actual) {
        assertArrayEquals(expected.getLightAvatarImage(), actual.getLightAvatarImage());
        assertArrayEquals(expected.getLightAvatarImageOriginal(), actual.getLightAvatarImageOriginal());
        assertArrayEquals(expected.getDarkAvatarImage(), actual.getDarkAvatarImage());
        assertArrayEquals(expected.getDarkAvatarImageOriginal(), actual.getDarkAvatarImageOriginal());
    }

    /** All components, also those in the header and in the footer of a dialog. */
    private Stream<Component> components(Component root) {
        return elements(root.getElement()).flatMap(element -> element.getComponent().stream());
    }

    private Stream<Element> elements(Element root) {
        return Stream.concat(Stream.of(root), root.getChildren().flatMap(this::elements));
    }

    private <T extends Component> T component(Component root, String id, Class<T> type) {
        return components(root).filter(component -> component.getId().orElse("").equals(id)).map(type::cast).findFirst().orElseThrow();
    }
}
