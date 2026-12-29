package com.smartdocs.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.smartdocs.dto.InvoiceResponse;
import com.smartdocs.dto.InvoiceSummaryResponse;
import com.smartdocs.dto.ValidationSeverity;
import com.smartdocs.dto.ValidationWarningDto;
import com.smartdocs.entity.ExtractionSource;
import com.smartdocs.entity.ExtractionStatus;
import com.smartdocs.entity.InvoiceReviewStatus;
import com.smartdocs.exception.InvalidDocumentException;
import com.smartdocs.exception.InvoiceNotFoundException;
import com.smartdocs.service.InvoiceService;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(InvoiceController.class)
class InvoiceControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private InvoiceService invoiceService;

    @Test
    void postInvoicesReturnsCreatedWithWarnings() throws Exception {
        UUID id = UUID.randomUUID();
        MockMultipartFile file = new MockMultipartFile(
                "file", "invoice.pdf", "application/pdf", "%PDF-1.4".getBytes());

        when(invoiceService.uploadAndProcess(any())).thenReturn(sampleResponse(id, true));

        mockMvc.perform(multipart("/api/invoices").file(file))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(id.toString()))
                .andExpect(jsonPath("$.reviewStatus").value("PENDING_REVIEW"))
                .andExpect(jsonPath("$.validationWarnings[0].code").value("TOTAL_MISMATCH"))
                .andExpect(jsonPath("$.possibleDuplicate").value(true));
    }

    @Test
    void postInvoicesRejectsInvalidDocumentWithBadRequest() throws Exception {
        MockMultipartFile file = new MockMultipartFile(
                "file", "bad.txt", "text/plain", "hello".getBytes());

        when(invoiceService.uploadAndProcess(any()))
                .thenThrow(new InvalidDocumentException("Unsupported file type '.txt'."));

        mockMvc.perform(multipart("/api/invoices").file(file))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("Unsupported file type '.txt'."));
    }

    @Test
    void getInvoicesReturnsSummaryList() throws Exception {
        UUID id = UUID.randomUUID();
        InvoiceSummaryResponse summary = new InvoiceSummaryResponse(
                id,
                "invoice.pdf",
                "application/pdf",
                ExtractionStatus.EXTRACTED,
                "Acme Inc",
                "INV-1",
                LocalDate.of(2026, 12, 1),
                null,
                "USD",
                new BigDecimal("100.00"),
                new BigDecimal("10.00"),
                new BigDecimal("110.00"),
                InvoiceReviewStatus.PENDING_REVIEW,
                false,
                0,
                0,
                Instant.now(),
                Instant.now()
        );
        when(invoiceService.listInvoices(null)).thenReturn(List.of(summary));

        mockMvc.perform(get("/api/invoices"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(id.toString()))
                .andExpect(jsonPath("$[0].vendorName").value("Acme Inc"));
    }

    @Test
    void getInvoiceByIdReturnsNotFoundWhenMissing() throws Exception {
        UUID id = UUID.randomUUID();
        when(invoiceService.getInvoice(id)).thenThrow(new InvoiceNotFoundException(id));

        mockMvc.perform(get("/api/invoices/{id}", id))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void getInvoiceWithInvalidUuidReturnsBadRequest() throws Exception {
        mockMvc.perform(get("/api/invoices/not-a-uuid"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    void putInvoiceUpdatesAndReturnsOk() throws Exception {
        UUID id = UUID.randomUUID();
        when(invoiceService.updateInvoice(eq(id), any())).thenReturn(sampleResponse(id, false));

        String body = """
                {
                  "vendorName": "Acme Inc",
                  "invoiceNumber": "INV-100",
                  "invoiceDate": "2026-12-01",
                  "subtotal": 100.00,
                  "taxAmount": 10.00,
                  "totalAmount": 110.00,
                  "reviewStatus": "APPROVED",
                  "reviewerNotes": "Looks good",
                  "lineItems": []
                }
                """;

        mockMvc.perform(put("/api/invoices/{id}", id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id.toString()));
    }

    private InvoiceResponse sampleResponse(UUID id, boolean duplicate) {
        return new InvoiceResponse(
                id,
                "invoice.pdf",
                "application/pdf",
                1024L,
                ExtractionSource.PDF_TEXT,
                ExtractionStatus.PARTIAL,
                null,
                "Acme Inc",
                "INV-100",
                LocalDate.of(2026, 12, 1),
                null,
                "USD",
                new BigDecimal("100.00"),
                new BigDecimal("10.00"),
                new BigDecimal("120.00"),
                "Sample text",
                InvoiceReviewStatus.PENDING_REVIEW,
                null,
                List.of(),
                List.of(new ValidationWarningDto(
                        "TOTAL_MISMATCH",
                        ValidationSeverity.ERROR,
                        "totalAmount",
                        "Mismatch",
                        new BigDecimal("110.00"),
                        new BigDecimal("120.00")
                )),
                duplicate,
                List.of(),
                Instant.now(),
                Instant.now()
        );
    }
}
