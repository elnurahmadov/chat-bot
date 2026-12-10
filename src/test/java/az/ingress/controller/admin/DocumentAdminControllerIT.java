package az.ingress.controller.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import az.ingress.AbstractIntegrationTest;
import az.ingress.ChatTestSupport;
import com.jayway.jsonpath.JsonPath;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;

/**
 * New versions and removal of documents. Every test retires the documents it creates, so that other test classes
 * (which share the container) do not retrieve them. JdbcTemplate is used only to inspect the database.
 */
@AutoConfigureMockMvc
class DocumentAdminControllerIT extends AbstractIntegrationTest {

    private static final String DOCUMENTS = "/api/v1/admin/documents";
    private static final String HEADER = ChatTestSupport.ADMIN_HEADER;
    private static final String ADMIN = "it.doc-admin";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void newVersionReplacesOldVersionInIndex() throws Exception {
        String v1 = upload("Kəşbek qaydası, versiya 1. " + UUID.randomUUID(), "Kəşbek qaydaları", "HR");

        String body = mockMvc.perform(multipart(DOCUMENTS + "/{id}/versions", v1)
                        .file(file("Kəşbek qaydası, versiya 2. " + UUID.randomUUID())).header(HEADER, ADMIN))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.version").value(2))
                .andExpect(jsonPath("$.previousVersionId").value(v1))
                // Metadata not given in the request is taken over from the old version
                .andExpect(jsonPath("$.title").value("Kəşbek qaydaları"))
                .andExpect(jsonPath("$.department").value("HR"))
                .andExpect(jsonPath("$.language").value("az"))
                .andExpect(jsonPath("$.chunkCount").value(1))
                .andReturn().getResponse().getContentAsString();
        String v2 = JsonPath.read(body, "$.id");

        assertThat(chunkCount(v1)).isZero();
        assertThat(chunkCount(v2)).isEqualTo(1);
        assertThat(documentRow(v1)).containsEntry("status", "SUPERSEDED").containsEntry("deleted", true)
                .containsEntry("deleted_by", ADMIN);
        mockMvc.perform(get(DOCUMENTS).header(HEADER, ADMIN))
                .andExpect(jsonPath("$[*].id", hasItem(v2)))
                .andExpect(jsonPath("$[*].id", not(hasItem(v1))));

        // The old version is no longer active
        mockMvc.perform(multipart(DOCUMENTS + "/{id}/versions", v1)
                        .file(file("Kəşbek qaydası, versiya 3. " + UUID.randomUUID())).header(HEADER, ADMIN))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("error.document.not-found"));

        remove(v2);
    }

    @Test
    void newVersionIdenticalToActiveDocumentIsRejectedAndOldVersionStays() throws Exception {
        String text = "Kəşbek eyni məzmun. " + UUID.randomUUID();
        String v1 = upload(text, "Eyni məzmun", null);

        mockMvc.perform(multipart(DOCUMENTS + "/{id}/versions", v1).file(file(text)).header(HEADER, ADMIN))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("error.document.duplicate"));

        assertThat(chunkCount(v1)).isEqualTo(1);
        assertThat(documentRow(v1)).containsEntry("status", "ACTIVE").containsEntry("deleted", false);
        remove(v1);
    }

    @Test
    void removedDocumentIsSoftDeletedAndLeavesIndex() throws Exception {
        String id = upload("Kəşbek silinəcək sənəd. " + UUID.randomUUID(), "Silinəcək", null);

        remove(id);

        assertThat(chunkCount(id)).isZero();
        assertThat(documentRow(id)).containsEntry("status", "REMOVED").containsEntry("deleted", true)
                .containsEntry("deleted_by", ADMIN);
        mockMvc.perform(get(DOCUMENTS).header(HEADER, ADMIN))
                .andExpect(jsonPath("$[*].id", not(hasItem(id))));
        mockMvc.perform(delete(DOCUMENTS + "/{id}", id).header(HEADER, ADMIN))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("error.document.not-found"));
    }

    @Test
    void unknownDocumentIsNotFound() throws Exception {
        UUID unknown = UUID.randomUUID();
        mockMvc.perform(delete(DOCUMENTS + "/{id}", unknown).header(HEADER, ADMIN))
                .andExpect(status().isNotFound());
        mockMvc.perform(multipart(DOCUMENTS + "/{id}/versions", unknown)
                        .file(file("Kəşbek. " + UUID.randomUUID())).header(HEADER, ADMIN))
                .andExpect(status().isNotFound());
    }

    @Test
    void sameFileCannotBeUploadedTwice() throws Exception {
        String text = "Kəşbek təkrar fayl. " + UUID.randomUUID();
        String id = upload(text, "Birinci", null);
        mockMvc.perform(multipart(DOCUMENTS).file(file(text)).header(HEADER, ADMIN))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("error.document.duplicate"));
        remove(id);
    }

    @Test
    void uploadedDocumentsAreListedWithAccessLevel() throws Exception {
        String id = ChatTestSupport.upload(mockMvc, "Kəşbek siyahı testi. " + UUID.randomUUID(), "Siyahı", "PUBLIC");
        mockMvc.perform(get(DOCUMENTS).header(HEADER, ADMIN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == '" + id + "')].accessLevel", contains("PUBLIC")));
        remove(id);
    }

    @Test
    void uploadedFileCanBeDownloadedAsUploaded() throws Exception {
        String text = "Kəşbek yüklənən fayl. " + UUID.randomUUID();
        String id = upload(text, "Endiriləcək", null);

        mockMvc.perform(get(DOCUMENTS).header(HEADER, ADMIN))
                .andExpect(jsonPath("$[?(@.id == '" + id + "')].fileAvailable", contains(true)));
        mockMvc.perform(get(DOCUMENTS + "/{id}/file", id).header(HEADER, ADMIN))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_PLAIN))
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, containsString("attachment")))
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, containsString("doc.txt")))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(content().bytes(text.getBytes(StandardCharsets.UTF_8)));

        remove(id);
    }

    @Test
    void newVersionKeepsTheFileOfEachVersion() throws Exception {
        String v1Text = "Kəşbek fayl versiya 1. " + UUID.randomUUID();
        String v1 = upload(v1Text, "Versiyalı fayl", null);
        String v2Text = "Kəşbek fayl versiya 2. " + UUID.randomUUID();
        String body = mockMvc.perform(multipart(DOCUMENTS + "/{id}/versions", v1).file(file(v2Text)).header(HEADER, ADMIN))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.fileAvailable").value(true))
                .andReturn().getResponse().getContentAsString();
        String v2 = JsonPath.read(body, "$.id");

        mockMvc.perform(get(DOCUMENTS + "/{id}/file", v2).header(HEADER, ADMIN))
                .andExpect(status().isOk())
                .andExpect(content().bytes(v2Text.getBytes(StandardCharsets.UTF_8)));
        // The old version is not active any more, but its file is kept in the database
        mockMvc.perform(get(DOCUMENTS + "/{id}/file", v1).header(HEADER, ADMIN))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("error.document.not-found"));
        assertThat(jdbcTemplate.queryForObject(
                "SELECT count(*) FROM document_file WHERE document_id = ?::uuid AND deleted = false", Integer.class, v1))
                .isEqualTo(1);

        remove(v2);
    }

    @Test
    void documentWithoutStoredFileIsNotDownloadable() throws Exception {
        String id = upload("Kəşbek köhnə sənəd. " + UUID.randomUUID(), "Faylsız", null);
        // Simulates a document uploaded before files were stored (soft delete keeps the row, as everywhere)
        jdbcTemplate.update("UPDATE document_file SET deleted = true, deleted_at = now(), deleted_by = 'it' "
                + "WHERE document_id = ?::uuid", id);

        mockMvc.perform(get(DOCUMENTS).header(HEADER, ADMIN))
                .andExpect(jsonPath("$[?(@.id == '" + id + "')].fileAvailable", contains(false)));
        mockMvc.perform(get(DOCUMENTS + "/{id}/file", id).header(HEADER, ADMIN))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("error.document.file-not-found"));

        remove(id);
    }

    @Test
    void downloadOfUnknownDocumentIsNotFound() throws Exception {
        mockMvc.perform(get(DOCUMENTS + "/{id}/file", UUID.randomUUID()).header(HEADER, ADMIN))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("error.document.not-found"));
        mockMvc.perform(get(DOCUMENTS + "/{id}/file", UUID.randomUUID())).andExpect(status().isUnauthorized());
    }

    @Test
    void missingAdminHeaderReturns401() throws Exception {
        mockMvc.perform(get(DOCUMENTS)).andExpect(status().isUnauthorized());
        mockMvc.perform(get(DOCUMENTS).header(ChatTestSupport.CUSTOMER_HEADER, "it.customer")).andExpect(status().isUnauthorized());
    }

    @Test
    void auditKeepsCitedChunkTextAfterDocumentIsRemoved() throws Exception {
        ChatTestSupport.stubModel(chatModel, "Cavab.", "BANK_RELATED");
        String id = ChatTestSupport.upload(mockMvc, "Kəşbek audit sənədi. " + UUID.randomUUID(), "Audit", "PUBLIC");
        String conversationId = ChatTestSupport.currentConversationId(mockMvc, "it.audit");

        String answer = ChatTestSupport.askOk(mockMvc, "it.audit", conversationId, "Kəşbek necə verilir?");
        String messageId = JsonPath.read(answer, "$.messageId");
        remove(id);

        List<Map<String, Object>> sources = jdbcTemplate.queryForList(
                "SELECT chunk_id, chunk_content FROM chat_message_source WHERE chat_message_id = ?::uuid", messageId);
        assertThat(sources).isNotEmpty().allSatisfy(source -> assertThat((String) source.get("chunk_content")).isNotBlank());
    }

    private String upload(String text, String title, String department) throws Exception {
        var request = multipart(DOCUMENTS).file(file(text)).param("title", title).param("language", "az").header(HEADER, ADMIN);
        if (department != null) {
            request.param("department", department);
        }
        String body = mockMvc.perform(request)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.version").value(1))
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.id");
    }

    private void remove(String id) throws Exception {
        mockMvc.perform(delete(DOCUMENTS + "/{id}", id).header(HEADER, ADMIN))
                .andExpect(status().isNoContent());
    }

    private int chunkCount(String documentId) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM vector_store WHERE metadata->>'documentId' = ?", Integer.class, documentId);
        return count == null ? 0 : count;
    }

    private Map<String, Object> documentRow(String id) {
        return jdbcTemplate.queryForMap("SELECT status, deleted, deleted_by FROM document WHERE id = ?::uuid", id);
    }

    private static MockMultipartFile file(String text) {
        return new MockMultipartFile("file", "doc.txt", "text/plain", text.getBytes(StandardCharsets.UTF_8));
    }
}
