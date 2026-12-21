package com.carddemo.card;

import com.carddemo.TestcontainersConfiguration;
import com.carddemo.auth.AuthController;
import com.carddemo.auth.SignonService;
import com.carddemo.seed.CardDemoSeedLoader;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class CreditCardCrudIntegrationTest {

    @Autowired
    private CardDemoSeedLoader seedLoader;

    @Autowired
    private SignonService signonService;

    @Autowired
    private CreditCardService creditCardService;

    @Autowired
    private MockMvc mockMvc;

    private String userToken;

    @BeforeEach
    void setup() throws Exception {
        seedLoader.loadFromDataDirectory(Path.of("..", "app", "data"));
        userToken = signonService.signon("USER0001", "PASSWORD").session().sessionToken();
    }

    @Test
    void creditCardListViewAndUpdateMatchLegacyContracts() throws Exception {
        // 50 seeded cards -> page size 7 -> page 1 has 7 items and hasNextPage=true
        CreditCardService.CardListPage page1 = creditCardService.listCards(null, null, 1);
        assertThat(page1.cards()).hasSize(7);
        assertThat(page1.hasNextPage()).isTrue();
        assertThat(page1.hasPrevPage()).isFalse();

        CreditCardService.CardView firstCard = page1.cards().get(0);

        // Filter by account ID
        CreditCardService.CardListPage byAcct = creditCardService.listCards(
                String.valueOf(firstCard.acctId()), null, 1);
        assertThat(byAcct.cards()).isNotEmpty();
        assertThat(byAcct.cards()).allMatch(c -> c.acctId().equals(firstCard.acctId()));

        // Invalid account filter returns exact COCRDLIC error
        mockMvc.perform(get("/api/cards")
                        .header(AuthController.SESSION_HEADER, userToken)
                        .param("acctId", "ABC"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(CreditCardService.MSG_INVALID_ACCT_FILTER));

        // Detail lookup
        mockMvc.perform(get("/api/cards/" + firstCard.cardNum())
                        .header(AuthController.SESSION_HEADER, userToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cardNum").value(firstCard.cardNum()));

        // Update validation: non-alpha embossed name rejected
        mockMvc.perform(put("/api/cards/" + firstCard.cardNum())
                        .header(AuthController.SESSION_HEADER, userToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"embossedName\":\"BAD123\",\"activeStatus\":\"Y\",\"expiryMonth\":12,\"expiryYear\":2029}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(CreditCardService.MSG_NAME_NOT_ALPHA));

        // Valid update succeeds and persists
        mockMvc.perform(put("/api/cards/" + firstCard.cardNum())
                        .header(AuthController.SESSION_HEADER, userToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"embossedName\":\"JANE DOE\",\"activeStatus\":\"N\",\"expiryMonth\":11,\"expiryYear\":2029}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value(CreditCardService.MSG_CHANGES_COMMITTED))
                .andExpect(jsonPath("$.card.embossedName").value("JANE DOE"))
                .andExpect(jsonPath("$.card.activeStatus").value("N"));

        // Repeating identical update returns NO_CHANGES
        mockMvc.perform(put("/api/cards/" + firstCard.cardNum())
                        .header(AuthController.SESSION_HEADER, userToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"embossedName\":\"JANE DOE\",\"activeStatus\":\"N\",\"expiryMonth\":11,\"expiryYear\":2029}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(CreditCardService.MSG_NO_CHANGES));
    }
}
