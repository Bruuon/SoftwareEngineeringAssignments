package elm.shop.controller;

import static org.hamcrest.Matchers.matchesPattern;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import elm.common.UserRole;
import elm.common.auth.IdentityHeaders;
import elm.shop.service.impl.LocalImageStorageService;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Import(LocalImageStorageService.class)
@WebMvcTest(FileController.class)
@AutoConfigureMockMvc
@DisplayName("上传图片静态访问回归测试")
class ImageUploadStaticResourceRegressionTest {

    @TempDir static Path tempDir;

    private final MockMvc mockMvc;

    @Autowired
    ImageUploadStaticResourceRegressionTest(MockMvc mockMvc) {
        this.mockMvc = mockMvc;
    }

    @DynamicPropertySource
    static void uploadProperties(DynamicPropertyRegistry registry) {
        registry.add("elm.upload.directory", () -> uploadRoot().toString());
        registry.add("elm.upload.max-size", () -> "5242880");
    }

    @Test
    @DisplayName("启动时不存在的上传目录也能在上传后通过返回 URL 访问")
    void uploadedImage_canBeReadWhenUploadDirectoryWasMissingAtStartup() throws Exception {
        assertFalse(Files.exists(uploadRoot()));
        byte[] bytes = new byte[] {(byte) 0x89, 0x50, 0x4E, 0x47, 13, 10, 26, 10};

        MvcResult result =
                mockMvc.perform(
                                multipart("/api/v1/files/images")
                                        .file(
                                                new MockMultipartFile(
                                                        "file", "dish.png", "image/png", bytes))
                                        .header(IdentityHeaders.USER_ID, "88")
                                        .header(
                                                IdentityHeaders.USER_ROLE,
                                                UserRole.MERCHANT.name()))
                        .andExpect(status().isOk())
                        .andExpect(
                                jsonPath("$.data")
                                        .value(
                                                matchesPattern(
                                                        "^/uploads/images/[0-9a-fA-F-]{36}\\.png$")))
                        .andReturn();

        String url = extractData(result);
        Path saved = uploadRoot().resolve(url.substring("/uploads/images/".length())).normalize();
        assertTrue(saved.startsWith(uploadRoot().normalize()));
        assertTrue(Files.exists(saved));

        byte[] downloaded =
                mockMvc.perform(get(url))
                        .andExpect(status().isOk())
                        .andExpect(content().contentTypeCompatibleWith("image/png"))
                        .andReturn()
                        .getResponse()
                        .getContentAsByteArray();
        assertArrayEquals(bytes, downloaded);
    }

    private static Path uploadRoot() {
        return tempDir.resolve("uploads").resolve("images");
    }

    private String extractData(MvcResult result) throws Exception {
        String json = result.getResponse().getContentAsString();
        Matcher matcher = Pattern.compile("\"data\"\\s*:\\s*\"([^\"]+)\"").matcher(json);
        assertTrue(matcher.find());
        return matcher.group(1);
    }
}
