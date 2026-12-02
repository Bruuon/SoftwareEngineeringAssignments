package elm.shop.controller;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.matchesPattern;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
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
@DisplayName("商家图片上传 Controller 测试")
class ImageUploadControllerTest {

    @TempDir static Path uploadDir;

    private final MockMvc mockMvc;

    @Autowired
    ImageUploadControllerTest(MockMvc mockMvc) {
        this.mockMvc = mockMvc;
    }

    @DynamicPropertySource
    static void uploadProperties(DynamicPropertyRegistry registry) {
        registry.add("elm.upload.directory", () -> uploadDir.toString());
        registry.add("elm.upload.max-size", () -> "5242880");
    }

    @Test
    @DisplayName("合法 PNG 上传成功并返回 uploads 访问路径")
    void uploadPng_success_returnsUploadsUrl() throws Exception {
        MockMultipartFile file =
                image("menu.png", "image/png", new byte[] {(byte) 0x89, 0x50, 0x4E, 0x47, 1});

        mockMvc.perform(
                        multipart("/api/v1/files/images")
                                .file(file)
                                .header(IdentityHeaders.USER_ID, "88")
                                .header(IdentityHeaders.USER_ROLE, UserRole.MERCHANT.name()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1))
                .andExpect(
                        jsonPath("$.data")
                                .value(matchesPattern("^/uploads/images/[0-9a-fA-F-]{36}\\.png$")));
    }

    @Test
    @DisplayName("合法 JPG/JPEG 上传成功")
    void uploadJpeg_success() throws Exception {
        MockMultipartFile jpg =
                image("dish.jpg", "image/jpeg", new byte[] {(byte) 0xFF, (byte) 0xD8, 1});
        MockMultipartFile jpeg =
                image("dish.jpeg", "image/jpeg", new byte[] {(byte) 0xFF, (byte) 0xD8, 2});

        mockMvc.perform(
                        multipart("/api/v1/files/images")
                                .file(jpg)
                                .header(IdentityHeaders.USER_ID, "88")
                                .header(IdentityHeaders.USER_ROLE, UserRole.MERCHANT.name()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").value(endsWith(".jpg")));

        mockMvc.perform(
                        multipart("/api/v1/files/images")
                                .file(jpeg)
                                .header(IdentityHeaders.USER_ID, "88")
                                .header(IdentityHeaders.USER_ROLE, UserRole.MERCHANT.name()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").value(endsWith(".jpeg")));
    }

    @Test
    @DisplayName("合法 WebP 上传成功")
    void uploadWebp_success() throws Exception {
        MockMultipartFile file = image("dish.webp", "image/webp", "RIFFxxxxWEBP".getBytes());

        mockMvc.perform(
                        multipart("/api/v1/files/images")
                                .file(file)
                                .header(IdentityHeaders.USER_ID, "88")
                                .header(IdentityHeaders.USER_ROLE, UserRole.MERCHANT.name()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").value(endsWith(".webp")));
    }

    @Test
    @DisplayName("空文件拒绝")
    void upload_emptyFile_returns400() throws Exception {
        MockMultipartFile file = image("empty.png", "image/png", new byte[0]);

        mockMvc.perform(
                        multipart("/api/v1/files/images")
                                .file(file)
                                .header(IdentityHeaders.USER_ID, "88")
                                .header(IdentityHeaders.USER_ROLE, UserRole.MERCHANT.name()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.msg").value("图片文件不能为空"));
    }

    @Test
    @DisplayName("超过大小限制拒绝")
    void upload_tooLarge_returns400() throws Exception {
        byte[] bytes = new byte[5 * 1024 * 1024 + 1];
        bytes[0] = (byte) 0x89;
        bytes[1] = 0x50;
        bytes[2] = 0x4E;
        bytes[3] = 0x47;
        MockMultipartFile file = image("large.png", "image/png", bytes);

        mockMvc.perform(
                        multipart("/api/v1/files/images")
                                .file(file)
                                .header(IdentityHeaders.USER_ID, "88")
                                .header(IdentityHeaders.USER_ROLE, UserRole.MERCHANT.name()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.msg").value("图片大小不能超过5MB"));
    }

    @Test
    @DisplayName("txt、exe 等非图片类型拒绝")
    void upload_nonImage_returns400() throws Exception {
        MockMultipartFile txt = image("note.txt", "text/plain", "hello".getBytes());
        MockMultipartFile exe =
                image("tool.exe", "application/octet-stream", new byte[] {'M', 'Z'});

        mockMvc.perform(
                        multipart("/api/v1/files/images")
                                .file(txt)
                                .header(IdentityHeaders.USER_ID, "88")
                                .header(IdentityHeaders.USER_ROLE, UserRole.MERCHANT.name()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.msg").value("仅支持 jpg、jpeg、png、webp 图片"));

        mockMvc.perform(
                        multipart("/api/v1/files/images")
                                .file(exe)
                                .header(IdentityHeaders.USER_ID, "88")
                                .header(IdentityHeaders.USER_ROLE, UserRole.MERCHANT.name()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.msg").value("仅支持 jpg、jpeg、png、webp 图片"));
    }

    @Test
    @DisplayName("文件名使用服务端 UUID，不能直接采用用户原文件名")
    void upload_usesGeneratedFileName() throws Exception {
        MockMultipartFile file =
                image("my-dish.png", "image/png", new byte[] {(byte) 0x89, 0x50, 0x4E, 0x47});

        mockMvc.perform(
                        multipart("/api/v1/files/images")
                                .file(file)
                                .header(IdentityHeaders.USER_ID, "88")
                                .header(IdentityHeaders.USER_ROLE, UserRole.MERCHANT.name()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").value(not(containsString("my-dish"))))
                .andExpect(
                        jsonPath("$.data")
                                .value(matchesPattern("^/uploads/images/[0-9a-fA-F-]{36}\\.png$")));
    }

    @Test
    @DisplayName("防止路径穿越")
    void upload_preventsPathTraversal() throws Exception {
        MockMultipartFile file =
                image("../evil.png", "image/png", new byte[] {(byte) 0x89, 0x50, 0x4E, 0x47});

        MvcResult result =
                mockMvc.perform(
                                multipart("/api/v1/files/images")
                                        .file(file)
                                        .header(IdentityHeaders.USER_ID, "88")
                                        .header(
                                                IdentityHeaders.USER_ROLE,
                                                UserRole.MERCHANT.name()))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.data").value(not(containsString(".."))))
                        .andReturn();

        String url = extractData(result);
        Path saved = uploadDir.resolve(url.substring("/uploads/images/".length())).normalize();
        assertTrue(saved.startsWith(uploadDir.normalize()));
    }

    @Test
    @DisplayName("返回 URL 对应资源可以通过 GET 访问")
    void uploadedResource_canBeReadByReturnedUrl() throws Exception {
        byte[] bytes = new byte[] {(byte) 0x89, 0x50, 0x4E, 0x47, 7};
        MvcResult result =
                mockMvc.perform(
                                multipart("/api/v1/files/images")
                                        .file(image("dish.png", "image/png", bytes))
                                        .header(IdentityHeaders.USER_ID, "88")
                                        .header(
                                                IdentityHeaders.USER_ROLE,
                                                UserRole.MERCHANT.name()))
                        .andExpect(status().isOk())
                        .andReturn();

        String url = extractData(result);

        byte[] downloaded =
                mockMvc.perform(get(url))
                        .andExpect(status().isOk())
                        .andExpect(content().contentTypeCompatibleWith("image/png"))
                        .andReturn()
                        .getResponse()
                        .getContentAsByteArray();
        assertArrayEquals(bytes, downloaded);
    }

    @Test
    @DisplayName("未登录不能上传")
    void upload_withoutLogin_returns401() throws Exception {
        mockMvc.perform(
                        multipart("/api/v1/files/images")
                                .file(
                                        image(
                                                "dish.png",
                                                "image/png",
                                                new byte[] {(byte) 0x89, 0x50, 0x4E, 0x47})))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.msg").value("未登录"));
    }

    @Test
    @DisplayName("顾客不能使用商家上传接口")
    void upload_customer_returns403() throws Exception {
        mockMvc.perform(
                        multipart("/api/v1/files/images")
                                .file(
                                        image(
                                                "dish.png",
                                                "image/png",
                                                new byte[] {(byte) 0x89, 0x50, 0x4E, 0x47}))
                                .header(IdentityHeaders.USER_ID, "1")
                                .header(IdentityHeaders.USER_ROLE, UserRole.CUSTOMER.name()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.msg").value("仅商家可操作"));
    }

    @Test
    @DisplayName("同名原文件不会覆盖已有文件")
    void upload_sameOriginalName_doesNotOverwrite() throws Exception {
        MockMultipartFile first =
                image("dish.png", "image/png", new byte[] {(byte) 0x89, 0x50, 0x4E, 0x47, 1});
        MockMultipartFile second =
                image("dish.png", "image/png", new byte[] {(byte) 0x89, 0x50, 0x4E, 0x47, 2});

        String firstUrl =
                extractData(
                        mockMvc.perform(
                                        multipart("/api/v1/files/images")
                                                .file(first)
                                                .header(IdentityHeaders.USER_ID, "88")
                                                .header(
                                                        IdentityHeaders.USER_ROLE,
                                                        UserRole.MERCHANT.name()))
                                .andExpect(status().isOk())
                                .andReturn());
        String secondUrl =
                extractData(
                        mockMvc.perform(
                                        multipart("/api/v1/files/images")
                                                .file(second)
                                                .header(IdentityHeaders.USER_ID, "88")
                                                .header(
                                                        IdentityHeaders.USER_ROLE,
                                                        UserRole.MERCHANT.name()))
                                .andExpect(status().isOk())
                                .andReturn());

        assertNotEquals(firstUrl, secondUrl);
        assertTrue(
                Files.exists(uploadDir.resolve(firstUrl.substring("/uploads/images/".length()))));
        assertTrue(
                Files.exists(uploadDir.resolve(secondUrl.substring("/uploads/images/".length()))));
    }

    private MockMultipartFile image(String originalFilename, String contentType, byte[] bytes) {
        return new MockMultipartFile("file", originalFilename, contentType, bytes);
    }

    private String extractData(MvcResult result) throws Exception {
        String json = result.getResponse().getContentAsString();
        Matcher matcher = Pattern.compile("\"data\"\\s*:\\s*\"([^\"]+)\"").matcher(json);
        assertTrue(matcher.find());
        return matcher.group(1);
    }
}
