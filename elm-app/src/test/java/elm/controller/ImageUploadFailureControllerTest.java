package elm.controller;

import elm.common.LoginUser;
import elm.common.UserRole;
import elm.filter.LoginCheckFilter;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@DisplayName("商家图片上传保存失败测试")
class ImageUploadFailureControllerTest {

    @TempDir
    static Path tempDir;

    static Path uploadPathFile = Paths.get(
            System.getProperty("java.io.tmpdir"),
            "eleme-lite-upload-blocker-" + System.nanoTime()
    );

    @Autowired
    private MockMvc mockMvc;

    @BeforeAll
    static void setUpUploadPathFile() throws Exception {
        Files.write(uploadPathFile, new byte[]{1});
    }

    @DynamicPropertySource
    static void uploadProperties(DynamicPropertyRegistry registry) {
        registry.add("elm.upload.directory", () -> uploadPathFile.toString());
        registry.add("elm.upload.max-size", () -> "5242880");
    }

    @Test
    @DisplayName("保存失败返回统一业务错误")
    void upload_saveFailure_returnsConflict() throws Exception {
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "dish.png",
                "image/png",
                new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47}
        );

        mockMvc.perform(multipart("/api/v1/files/images")
                        .file(file)
                        .session(session(88L, UserRole.MERCHANT)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.msg").value("图片保存失败"));
    }

    private MockHttpSession session(Long id, UserRole role) {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(LoginCheckFilter.SESSION_KEY, new LoginUser(id, role));
        return session;
    }
}
