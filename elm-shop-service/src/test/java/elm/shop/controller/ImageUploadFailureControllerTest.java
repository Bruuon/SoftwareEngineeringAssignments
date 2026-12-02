package elm.shop.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import elm.common.UserRole;
import elm.common.auth.IdentityHeaders;
import elm.shop.service.impl.LocalImageStorageService;

import org.junit.jupiter.api.BeforeAll;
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

import java.nio.file.Files;
import java.nio.file.Path;

@Import(LocalImageStorageService.class)
@WebMvcTest(FileController.class)
@AutoConfigureMockMvc
@DisplayName("商家图片上传保存失败测试")
class ImageUploadFailureControllerTest {

    @TempDir static Path tempDir;

    private final MockMvc mockMvc;

    @Autowired
    ImageUploadFailureControllerTest(MockMvc mockMvc) {
        this.mockMvc = mockMvc;
    }

    @BeforeAll
    static void setUpUploadPathFile() throws Exception {
        Files.write(tempDir.resolve("blocker"), new byte[] {1});
    }

    @DynamicPropertySource
    static void uploadProperties(DynamicPropertyRegistry registry) {
        registry.add("elm.upload.directory", () -> tempDir.resolve("blocker").toString());
        registry.add("elm.upload.max-size", () -> "5242880");
    }

    @Test
    @DisplayName("保存失败返回统一业务错误")
    void upload_saveFailure_returnsConflict() throws Exception {
        MockMultipartFile file =
                new MockMultipartFile(
                        "file",
                        "dish.png",
                        "image/png",
                        new byte[] {(byte) 0x89, 0x50, 0x4E, 0x47});

        mockMvc.perform(
                        multipart("/api/v1/files/images")
                                .file(file)
                                .header(IdentityHeaders.USER_ID, "88")
                                .header(IdentityHeaders.USER_ROLE, UserRole.MERCHANT.name()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.msg").value("图片保存失败"));
    }
}
