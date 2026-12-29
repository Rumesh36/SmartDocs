package com.smartdocs.service.ai;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartdocs.dto.ExtractedInvoiceData;
import com.smartdocs.dto.ExtractedInvoiceData.ExtractedLineItemData;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;

/**
 * Safely parses structured invoice JSON returned by AI extraction providers into
 * {@link ExtractedInvoiceData}, leaving missing, invalid, or uncertain values as {@code null}.
 */
final class InvoiceExtractionJsonParser {

    static final String SYSTEM_PROMPT = """
            You are an invoice data extraction engine.
            Extract ONLY information explicitly present in the provided document text.
            Rules:
            - If any field is missing, ambiguous, illegible, or uncertain, return null. NEVER guess or invent values.
            - Return ONLY a valid JSON object matching this exact schema:
              {
                "vendorName": string | null,
                "invoiceNumber": string | null,
                "invoiceDate": "YYYY-MM-DD" | null,
                "dueDate": "YYYY-MM-DD" | null,
                "currency": string | null,
                "subtotal": number | null,
                "taxAmount": number | null,
                "totalAmount": number | null,
                "lineItems": [
                  {
                    "description": string | null,
                    "quantity": number | null,
                    "unitPrice": number | null,
                    "lineTotal": number | null
                  }
                ]
              }
            - Use plain decimal numbers without currency symbols or thousands separators.
            - Use an ISO 3-letter currency code only if clearly stated or unambiguous, otherwise null.
            - If no line items are explicitly listed, return an empty array [].
            """;

    private InvoiceExtractionJsonParser() {
    }

    static ExtractedInvoiceData parse(ObjectMapper objectMapper, String rawContent)
            throws JsonProcessingException {
        if (rawContent == null || rawContent.isBlank()) {
            throw new IllegalArgumentException("Model returned empty JSON content.");
        }

        String cleaned = stripCodeFences(rawContent);
        JsonNode node = objectMapper.readTree(cleaned);
        if (node == null || !node.isObject()) {
            throw new IllegalArgumentException("Model response JSON must be an object.");
        }

        List<ExtractedLineItemData> lineItems = new ArrayList<>();
        JsonNode itemsNode = node.get("lineItems");
        if (itemsNode != null && itemsNode.isArray()) {
            for (JsonNode item : itemsNode) {
                if (item != null && item.isObject()) {
                    lineItems.add(new ExtractedLineItemData(
                            readTextOrNull(item, "description"),
                            readDecimalOrNull(item, "quantity"),
                            readDecimalOrNull(item, "unitPrice"),
                            readDecimalOrNull(item, "lineTotal")
                    ));
                }
            }
        }

        return new ExtractedInvoiceData(
                readTextOrNull(node, "vendorName"),
                readTextOrNull(node, "invoiceNumber"),
                readDateOrNull(node, "invoiceDate"),
                readDateOrNull(node, "dueDate"),
                readTextOrNull(node, "currency"),
                readDecimalOrNull(node, "subtotal"),
                readDecimalOrNull(node, "taxAmount"),
                readDecimalOrNull(node, "totalAmount"),
                lineItems
        );
    }

    private static String stripCodeFences(String text) {
        String trimmed = text.trim();
        if (trimmed.startsWith("```")) {
            int firstNewline = trimmed.indexOf('\n');
            if (firstNewline >= 0) {
                trimmed = trimmed.substring(firstNewline + 1);
            }
            if (trimmed.endsWith("```")) {
                trimmed = trimmed.substring(0, trimmed.length() - 3);
            }
        }
        return trimmed.trim();
    }

    private static String readTextOrNull(JsonNode parent, String field) {
        JsonNode value = parent.get(field);
        if (value == null || value.isNull()) {
            return null;
        }
        String text = value.asText().trim();
        return text.isEmpty() || "null".equalsIgnoreCase(text) ? null : text;
    }

    private static BigDecimal readDecimalOrNull(JsonNode parent, String field) {
        JsonNode value = parent.get(field);
        if (value == null || value.isNull()) {
            return null;
        }
        if (value.isNumber()) {
            return value.decimalValue();
        }
        if (value.isTextual()) {
            String text = value.asText().trim();
            if (text.isEmpty() || "null".equalsIgnoreCase(text)) {
                return null;
            }
            try {
                return new BigDecimal(text);
            } catch (NumberFormatException ex) {
                return null;
            }
        }
        return null;
    }

    private static LocalDate readDateOrNull(JsonNode parent, String field) {
        String text = readTextOrNull(parent, field);
        if (text == null) {
            return null;
        }
        try {
            return LocalDate.parse(text);
        } catch (DateTimeParseException ex) {
            return null;
        }
    }
}
