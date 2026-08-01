package ca.demo.treasury.web;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ca.demo.treasury.domain.InvalidStateTransitionException;
import ca.demo.treasury.domain.Trade;
import ca.demo.treasury.domain.TradeAudit;
import ca.demo.treasury.domain.TradeFixtures;
import ca.demo.treasury.domain.TradeStatus;
import ca.demo.treasury.domain.Valuation;
import ca.demo.treasury.service.BusinessRuleException;
import ca.demo.treasury.service.CreateTradeCommand;
import ca.demo.treasury.service.DuplicateTradeException;
import ca.demo.treasury.service.TradeNotFoundException;
import ca.demo.treasury.service.TradeService;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Web-layer tests: HTTP mapping, JSON conversion, request validation and error translation.
 *
 * <p>@WebMvcTest loads only the MVC slice (controllers and the @RestControllerAdvice),
 * so no database is needed. TradeService is replaced by a Mockito mock.
 */
@WebMvcTest(TradeController.class)
class TradeControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private TradeService tradeService;

    // ---------- POST /api/trades ----------

    @Test
    void createTradeReturns201WithLocationAndBody() throws Exception {
        when(tradeService.createTrade(any(CreateTradeCommand.class), eq("alice")))
                .thenReturn(TradeFixtures.aTBill("TB-W-001"));

        mockMvc.perform(post("/api/trades")
                        .header("X-User", "alice")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createJson("T_BILL", "RBC Capital Markets", "1000000.00")))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", endsWith("/api/trades/TB-W-001")))
                .andExpect(jsonPath("$.tradeRef").value("TB-W-001"))
                .andExpect(jsonPath("$.status").value("NEW"));
    }

    @Test
    void createTradeRejectsInvalidBodyWith400AndFieldDetails() throws Exception {
        mockMvc.perform(post("/api/trades")
                        .header("X-User", "alice")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createJson("T_BILL", "", "-5")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.details[*]", hasItem(containsString("notional"))))
                .andExpect(jsonPath("$.details[*]", hasItem(containsString("counterparty"))));

        verifyNoInteractions(tradeService);
    }

    @Test
    void createTradeRequiresUserHeader() throws Exception {
        mockMvc.perform(post("/api/trades")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createJson("T_BILL", "RBC", "100.00")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("X-User")));

        verifyNoInteractions(tradeService);
    }

    @Test
    void createTradeRejectsTooLongUserName() throws Exception {
        mockMvc.perform(post("/api/trades")
                        .header("X-User", "x".repeat(60))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createJson("T_BILL", "RBC", "100.00")))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(tradeService);
    }

    @Test
    void createTradeRejectsUnknownTradeType() throws Exception {
        mockMvc.perform(post("/api/trades")
                        .header("X-User", "alice")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createJson("SWAP", "RBC", "100.00")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        verifyNoInteractions(tradeService);
    }

    @Test
    void createTradeDuplicateReturns409() throws Exception {
        when(tradeService.createTrade(any(CreateTradeCommand.class), eq("alice")))
                .thenThrow(new DuplicateTradeException("TB-W-001"));

        mockMvc.perform(post("/api/trades")
                        .header("X-User", "alice")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createJson("T_BILL", "RBC", "100.00")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(containsString("TB-W-001")));
    }

    @Test
    void createTradeDomainRuleViolationReturns422() throws Exception {
        when(tradeService.createTrade(any(CreateTradeCommand.class), eq("alice")))
                .thenThrow(new IllegalArgumentException("maturity date must be after settlement date"));

        mockMvc.perform(post("/api/trades")
                        .header("X-User", "alice")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createJson("T_BILL", "RBC", "100.00")))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.message").value(containsString("maturity")));
    }

    // ---------- GET /api/trades ----------

    @Test
    void getTradeReturnsTrade() throws Exception {
        when(tradeService.getByRef("TB-W-001")).thenReturn(TradeFixtures.aTBill("TB-W-001"));

        mockMvc.perform(get("/api/trades/TB-W-001"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tradeRef").value("TB-W-001"))
                .andExpect(jsonPath("$.tradeType").value("T_BILL"))
                .andExpect(jsonPath("$.currency").value("CAD"));
    }

    @Test
    void getUnknownTradeReturns404() throws Exception {
        when(tradeService.getByRef("NOPE")).thenThrow(new TradeNotFoundException("NOPE"));

        mockMvc.perform(get("/api/trades/NOPE"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.message").value(containsString("NOPE")));
    }

    @Test
    void listTradesFiltersByStatus() throws Exception {
        Trade validated = TradeFixtures.aTBill("TB-W-002");
        validated.transitionTo(TradeStatus.VALIDATED);
        when(tradeService.listTrades(TradeStatus.VALIDATED)).thenReturn(List.of(validated));

        mockMvc.perform(get("/api/trades").param("status", "VALIDATED"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].tradeRef").value("TB-W-002"))
                .andExpect(jsonPath("$[0].status").value("VALIDATED"));
    }

    @Test
    void listTradesRejectsUnknownStatusValue() throws Exception {
        mockMvc.perform(get("/api/trades").param("status", "FOO"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("status")));

        verifyNoInteractions(tradeService);
    }

    // ---------- POST /api/trades/{ref}/transitions ----------

    @Test
    void transitionReturnsUpdatedTrade() throws Exception {
        Trade validated = TradeFixtures.aTBill("TB-W-003");
        validated.transitionTo(TradeStatus.VALIDATED);
        when(tradeService.transition("TB-W-003", TradeStatus.VALIDATED, "bob", "checked"))
                .thenReturn(validated);

        mockMvc.perform(post("/api/trades/TB-W-003/transitions")
                        .header("X-User", "bob")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"targetStatus\":\"VALIDATED\",\"comment\":\"checked\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("VALIDATED"));
    }

    @Test
    void transitionRequiresTargetStatus() throws Exception {
        mockMvc.perform(post("/api/trades/TB-W-003/transitions")
                        .header("X-User", "bob")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"comment\":\"no target\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.details[*]", hasItem(containsString("targetStatus"))));

        verifyNoInteractions(tradeService);
    }

    @Test
    void invalidTransitionReturns409() throws Exception {
        when(tradeService.transition("TB-W-004", TradeStatus.SETTLED, "bob", null))
                .thenThrow(new InvalidStateTransitionException(TradeStatus.NEW, TradeStatus.SETTLED));

        mockMvc.perform(post("/api/trades/TB-W-004/transitions")
                        .header("X-User", "bob")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"targetStatus\":\"SETTLED\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(containsString("NEW")));
    }

    @Test
    void businessRuleViolationReturns422() throws Exception {
        when(tradeService.transition("TB-W-005", TradeStatus.SETTLED, "bob", null))
                .thenThrow(new BusinessRuleException("cannot be settled before its settlement date"));

        mockMvc.perform(post("/api/trades/TB-W-005/transitions")
                        .header("X-User", "bob")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"targetStatus\":\"SETTLED\"}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.message").value(containsString("settlement date")));
    }

    @Test
    void optimisticLockConflictReturns409() throws Exception {
        when(tradeService.transition("TB-W-006", TradeStatus.VALIDATED, "bob", null))
                .thenThrow(new ObjectOptimisticLockingFailureException(Trade.class, 1L));

        mockMvc.perform(post("/api/trades/TB-W-006/transitions")
                        .header("X-User", "bob")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"targetStatus\":\"VALIDATED\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(containsString("modified")));
    }

    // ---------- history and valuation ----------

    @Test
    void historyReturnsAuditRecords() throws Exception {
        when(tradeService.getHistory("TB-W-007")).thenReturn(List.of(
                new TradeAudit(1L, null, TradeStatus.NEW, "alice", "Trade created"),
                new TradeAudit(1L, TradeStatus.NEW, TradeStatus.VALIDATED, "bob", "ok")));

        mockMvc.perform(get("/api/trades/TB-W-007/history"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].newStatus").value("NEW"))
                .andExpect(jsonPath("$[0].changedBy").value("alice"))
                .andExpect(jsonPath("$[1].oldStatus").value("NEW"))
                .andExpect(jsonPath("$[1].newStatus").value("VALIDATED"));
    }

    @Test
    void valuationReturnsCashFlows() throws Exception {
        when(tradeService.valuate("TB-W-008")).thenReturn(new Valuation(100,
                new BigDecimal("990099.01"), new BigDecimal("1000000.00"), new BigDecimal("9900.99")));

        mockMvc.perform(get("/api/trades/TB-W-008/valuation"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tradeRef").value("TB-W-008"))
                .andExpect(jsonPath("$.days").value(100))
                .andExpect(jsonPath("$.settlementAmount").value(990099.01))
                .andExpect(jsonPath("$.interest").value(9900.99));
    }

    // ---------- generic error handling ----------

    @Test
    void unknownPathReturns404NotInternalError() throws Exception {
        mockMvc.perform(get("/api/does-not-exist"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void unexpectedExceptionReturns500WithoutLeakingDetails() throws Exception {
        when(tradeService.getByRef("BOOM")).thenThrow(new RuntimeException("secret database detail"));

        mockMvc.perform(get("/api/trades/BOOM"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.message").value("Internal server error"));
    }

    // ---------- helpers ----------

    /** Builds a create-trade JSON body; only the fields the tests vary are parameters. */
    private static String createJson(String tradeType, String counterparty, String notional) {
        return """
                {"tradeRef":"TB-W-001","tradeType":"%s","counterparty":"%s","currency":"CAD",
                 "notional":%s,"ratePct":2.75,"tradeDate":"2026-11-27",
                 "settlementDate":"2026-11-28","maturityDate":"2027-02-26"}
                """.formatted(tradeType, counterparty, notional);
    }
}
