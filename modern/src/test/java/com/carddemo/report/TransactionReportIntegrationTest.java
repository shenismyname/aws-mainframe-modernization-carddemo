package com.carddemo.report;

import com.carddemo.TestcontainersConfiguration;
import com.carddemo.seed.CardDemoSeedLoader;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class TransactionReportIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private CardDemoSeedLoader seedLoader;

    @Autowired
    private ObjectMapper objectMapper;

    @BeforeEach
    void setup() throws Exception {
        seedLoader.loadFromDataDirectory(Path.of("..", "app", "data"));
    }

    @Test
    void corpt00cAndCbtrn03cValidateDatesAndComputeAccountAndGrandTotals() throws Exception {
        MvcResult login = mockMvc.perform(post("/api/auth/signon")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userId\":\"USER0001\",\"password\":\"PASSWORD\"}"))
                .andExpect(status().isOk())
                .andReturn();
        String token = objectMapper.readTree(login.getResponse().getContentAsString())
                .get("session").get("sessionToken").asText();

        // Invalid custom date rejected via CeedaysDateValidator
        mockMvc.perform(post("/api/reports/transactions")
                        .header("X-CardDemo-Session", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "reportType": "CUSTOM",
                                  "startDate": "2023-02-29",
                                  "endDate": "2023-03-01",
                                  "confirm": true
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(TransactionReportService.MSG_INVALID_START_DATE));

        // Unconfirmed request prompts confirmation
        mockMvc.perform(post("/api/reports/transactions")
                        .header("X-CardDemo-Session", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "reportType": "CUSTOM",
                                  "startDate": "2020-01-01",
                                  "endDate": "2025-12-31",
                                  "confirm": false
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.generated").value(false))
                .andExpect(jsonPath("$.message").value(TransactionReportService.MSG_CONFIRM_PRINT));

        // Confirmed wide custom range includes seeded transactions and computes totals
        MvcResult reportRes = mockMvc.perform(post("/api/reports/transactions")
                        .header("X-CardDemo-Session", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "reportType": "CUSTOM",
                                  "startDate": "2020-01-01",
                                  "endDate": "2025-12-31",
                                  "confirm": true
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.generated").value(true))
                .andReturn();

        JsonNode body = objectMapper.readTree(reportRes.getResponse().getContentAsString());
        assertThat(body.get("accountGroups").size()).isGreaterThan(0);
        assertThat(body.get("renderedLines").size()).isGreaterThan(2);
    }
}
