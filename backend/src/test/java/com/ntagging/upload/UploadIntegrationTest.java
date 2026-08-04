package com.ntagging.upload;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 验证受控上传的认证、签名、容量、服务端命名和公开读取边界。 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class UploadIntegrationTest {

    private static final String TOKEN = UUID.randomUUID().toString().replace("-", "");
    private static final Path STORAGE_ROOT = Path.of("target", "test-storage", "codex_t4_" + TOKEN)
            .toAbsolutePath().normalize();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @DynamicPropertySource
    static void storageProperty(DynamicPropertyRegistry registry) {
        registry.add("ntagging.storage.root", () -> STORAGE_ROOT.toString());
    }

    @BeforeAll
    static void createUniqueRoot() throws Exception {
        Files.createDirectories(STORAGE_ROOT);
    }

    @AfterAll
    static void removeUniqueRootAndAssertEmpty() throws Exception {
        if (Files.exists(STORAGE_ROOT)) {
            try (var entries = Files.walk(STORAGE_ROOT)) {
                entries.sorted(Comparator.reverseOrder()).forEach(path -> {
                    try {
                        Files.delete(path);
                    } catch (Exception exception) {
                        throw new IllegalStateException("Cannot clean unique upload fixture", exception);
                    }
                });
            }
        }
        assertThat(Files.exists(STORAGE_ROOT)).isFalse();
    }

    @Test
    void imageAndDocumentFormatsUseGeneratedSafePathsAndArePubliclyReadable() throws Exception {
        withAdmin(client -> {
            assertUpload(client, "PRODUCT_IMAGE", "image/jpeg", "../../attack.jpg",
                    new byte[]{(byte) 0xff, (byte) 0xd8, (byte) 0xff, 0x00}, ".jpg");
            assertUpload(client, "PRODUCT_IMAGE", "image/png", "image.png",
                    new byte[]{(byte) 0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a}, ".png");
            assertUpload(client, "PRODUCT_IMAGE", "image/webp", "image.webp",
                    new byte[]{0x52, 0x49, 0x46, 0x46, 0, 0, 0, 0, 0x57, 0x45, 0x42, 0x50}, ".webp");
            assertUpload(client, "PRODUCT_DOCUMENT", "application/pdf", "spec.pdf",
                    new byte[]{0x25, 0x50, 0x44, 0x46, 0x2d, 0x31}, ".pdf");

            assertThat(Files.walk(STORAGE_ROOT).filter(Files::isRegularFile).count()).isEqualTo(4);
        });
    }

    @Test
    void invalidPurposeEmptyMismatchAndOversizeAreRejectedWithoutFiles() throws Exception {
        withAdmin(client -> {
            long before = regularFileCount();
            MockMultipartFile validImage = new MockMultipartFile(
                    "file", "valid.jpg", "image/jpeg",
                    new byte[]{(byte) 0xff, (byte) 0xd8, (byte) 0xff, 0x00});
            mockMvc.perform(multipart("/api/admin/uploads")
                            .file(validImage).param("purpose", "PRODUCT_IMAGE")
                            .with(org.springframework.security.test.web.servlet.request
                                    .SecurityMockMvcRequestPostProcessors.csrf()))
                    .andExpect(status().isUnauthorized());
            mockMvc.perform(multipart("/api/admin/uploads")
                            .file(validImage).param("purpose", "PRODUCT_IMAGE").session(client.session()))
                    .andExpect(status().isForbidden());

            upload(client, "PRODUCT_IMAGE", new MockMultipartFile(
                    "file", "fake.jpg", "image/jpeg", new byte[]{0x25, 0x50, 0x44, 0x46, 0x2d}))
                    .andExpect(status().isBadRequest());
            upload(client, "PRODUCT_IMAGE", new MockMultipartFile(
                    "file", "spoofed.jpg", "image/png",
                    new byte[]{(byte) 0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a}))
                    .andExpect(status().isBadRequest());
            upload(client, "PRODUCT_IMAGE", new MockMultipartFile(
                    "file", "empty.png", "image/png", new byte[0]))
                    .andExpect(status().isBadRequest());
            upload(client, "UNKNOWN", new MockMultipartFile(
                    "file", "image.png", "image/png",
                    new byte[]{(byte) 0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a}))
                    .andExpect(status().isBadRequest());

            byte[] oversized = new byte[8 * 1024 * 1024 + 1];
            oversized[0] = (byte) 0xff;
            oversized[1] = (byte) 0xd8;
            oversized[2] = (byte) 0xff;
            upload(client, "PRODUCT_IMAGE", new MockMultipartFile(
                    "file", "large.jpg", "image/jpeg", oversized))
                    .andExpect(status().isPayloadTooLarge());

            byte[] oversizedPdf = new byte[20 * 1024 * 1024 + 1];
            oversizedPdf[0] = 0x25;
            oversizedPdf[1] = 0x50;
            oversizedPdf[2] = 0x44;
            oversizedPdf[3] = 0x46;
            oversizedPdf[4] = 0x2d;
            upload(client, "PRODUCT_DOCUMENT", new MockMultipartFile(
                    "file", "large.pdf", "application/pdf", oversizedPdf))
                    .andExpect(status().isPayloadTooLarge());
            assertThat(regularFileCount()).isEqualTo(before);
        });
    }

    private void assertUpload(
            AuthenticatedClient client, String purpose, String mime, String originalName, byte[] bytes,
            String expectedExtension) throws Exception {
        MvcResult result = upload(client, purpose, new MockMultipartFile("file", originalName, mime, bytes))
                .andExpect(status().isCreated())
                .andReturn();
        String url = objectMapper.readTree(result.getResponse().getContentAsString()).path("url").asText();
        assertThat(url).startsWith(purpose.equals("PRODUCT_IMAGE") ? "/uploads/images/" : "/uploads/documents/")
                .endsWith(expectedExtension)
                .doesNotContain("attack", "..", "\\");
        mockMvc.perform(get(url)).andExpect(status().isOk());
    }

    private org.springframework.test.web.servlet.ResultActions upload(
            AuthenticatedClient client, String purpose, MockMultipartFile file) throws Exception {
        return mockMvc.perform(multipart("/api/admin/uploads")
                .file(file).param("purpose", purpose)
                .session(client.session())
                .with(org.springframework.security.test.web.servlet.request
                        .SecurityMockMvcRequestPostProcessors.csrf()));
    }

    private long regularFileCount() throws Exception {
        try (var files = Files.walk(STORAGE_ROOT)) {
            return files.filter(Files::isRegularFile).count();
        }
    }

    private void withAdmin(AdminAssertion assertion) throws Exception {
        String username = "codex_t4_" + UUID.randomUUID();
        String password = "Upload-Secret-58!";
        try {
            jdbcTemplate.update("""
                            INSERT INTO admin_users(username, password_hash, enabled, created_at, updated_at)
                            VALUES (?, ?, TRUE, CURRENT_TIMESTAMP(6), CURRENT_TIMESTAMP(6))
                            """, username, passwordEncoder.encode(password));
            MvcResult login = mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                            .post("/api/admin/auth/login")
                            .with(org.springframework.security.test.web.servlet.request
                                    .SecurityMockMvcRequestPostProcessors.csrf())
                            .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of("username", username, "password", password))))
                    .andExpect(status().isOk()).andReturn();
            assertion.verify(new AuthenticatedClient((MockHttpSession) login.getRequest().getSession(false)));
        } finally {
            jdbcTemplate.update("DELETE FROM admin_users WHERE username = ?", username);
            assertThat(jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM admin_users WHERE username = ?", Integer.class, username)).isZero();
        }
    }

    @FunctionalInterface
    private interface AdminAssertion {
        void verify(AuthenticatedClient client) throws Exception;
    }

    private record AuthenticatedClient(MockHttpSession session) {
    }
}
