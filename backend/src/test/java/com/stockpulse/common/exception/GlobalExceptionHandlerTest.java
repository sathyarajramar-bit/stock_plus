package com.stockpulse.common.exception;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.stockpulse.common.api.ApiResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

class GlobalExceptionHandlerTest {

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new ProbeController())
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void businessExceptionUsesItsCodeStatusAndMessage() throws Exception {
        mockMvc.perform(get("/probe/missing"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("NOT_FOUND"))
                .andExpect(jsonPath("$.error.message").value("Stock not found: XYZ"));
    }

    @Test
    void conflictIsReportedAs409() throws Exception {
        mockMvc.perform(get("/probe/conflict"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("CONFLICT"));
    }

    @Test
    void invalidBodyListsEveryFieldViolation() throws Exception {
        mockMvc.perform(post("/probe/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"symbol\":\"\",\"quantity\":0}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.error.details.length()").value(2))
                .andExpect(jsonPath("$.error.details[?(@.field=='symbol')].message").value("must not be blank"))
                .andExpect(jsonPath("$.error.details[?(@.field=='quantity')].message")
                        .value("must be greater than or equal to 1"));
    }

    @Test
    void unreadableJsonIsAMalformedRequest() throws Exception {
        mockMvc.perform(post("/probe/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{not json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("MALFORMED_REQUEST"))
                .andExpect(jsonPath("$.error.message").value("Request body is missing or is not valid JSON"));
    }

    @Test
    void wrongPathVariableTypeIsAValidationFailure() throws Exception {
        mockMvc.perform(get("/probe/items/abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.error.details[0].field").value("id"));
    }

    @Test
    void unsupportedMethodIsReportedAs405() throws Exception {
        mockMvc.perform(post("/probe/missing"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.error.code").value("METHOD_NOT_ALLOWED"));
    }

    @Test
    void unexpectedExceptionDoesNotLeakInternals() throws Exception {
        mockMvc.perform(get("/probe/crash"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.error.code").value("INTERNAL_ERROR"))
                .andExpect(content().string(not(containsString("secret-table"))));
    }

    record OrderRequest(@NotBlank String symbol, @Min(1) int quantity) {
    }

    @RestController
    static class ProbeController {

        @GetMapping("/probe/missing")
        ApiResponse<String> missing() {
            throw new ResourceNotFoundException("Stock", "XYZ");
        }

        @GetMapping("/probe/conflict")
        ApiResponse<String> conflict() {
            throw new BusinessException(ErrorCode.CONFLICT, "Already exists");
        }

        @GetMapping("/probe/crash")
        ApiResponse<String> crash() {
            throw new IllegalStateException("could not read secret-table");
        }

        @GetMapping("/probe/items/{id}")
        ApiResponse<Long> item(@PathVariable Long id) {
            return ApiResponse.ok(id);
        }

        @PostMapping("/probe/orders")
        ApiResponse<String> order(@Valid @RequestBody OrderRequest request) {
            return ApiResponse.ok(request.symbol());
        }
    }
}
