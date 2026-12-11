package com.Brandon.ledger_service.plaid;

import com.Brandon.ledger_service.exception.ExternalServiceException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

// Private API: Plaid (https://plaid.com/docs/api/). Every call is
// authenticated with our client_id + secret from the Plaid dashboard, and
// per-bank calls additionally need that bank's access_token, obtained through
// the OAuth-style Plaid Link flow. Sandbox mode returns realistic fake banks.
@Component
public class PlaidClient {

    private final RestClient restClient;
    private final JsonMapper jsonMapper;
    private final String clientId;
    private final String secret;
    private final String environment;
    private final List<String> countryCodes;

    public PlaidClient(JsonMapper jsonMapper,
                       @Value("${app.plaid.client-id:}") String clientId,
                       @Value("${app.plaid.secret:}") String secret,
                       @Value("${app.plaid.env:sandbox}") String environment,
                       @Value("${app.plaid.base-url:}") String baseUrlOverride,
                       @Value("${app.plaid.country-codes:US}") List<String> countryCodes) {
        this.jsonMapper = jsonMapper;
        this.clientId = clientId;
        this.secret = secret;
        this.environment = environment;
        this.countryCodes = countryCodes;
        String baseUrl = !baseUrlOverride.isBlank() ? baseUrlOverride
                : "production".equals(environment) ? "https://production.plaid.com" : "https://sandbox.plaid.com";
        this.restClient = RestClient.builder().baseUrl(baseUrl).build();
    }

    public boolean isConfigured() {
        return !clientId.isBlank() && !secret.isBlank();
    }

    public boolean isSandbox() {
        return !"production".equals(environment);
    }

    public JsonNode createLinkToken(String clientUserId, String clientName) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("client_name", clientName);
        body.put("user", Map.of("client_user_id", clientUserId));
        body.put("products", List.of("transactions"));
        body.put("country_codes", countryCodes);
        body.put("language", "en");
        return call("/link/token/create", body);
    }

    public JsonNode exchangePublicToken(String publicToken) {
        return call("/item/public_token/exchange", Map.of("public_token", publicToken));
    }

    // Sandbox only: creates a public token without the Link UI, so the full
    // flow can be demoed from Postman.
    public JsonNode sandboxCreatePublicToken(String institutionId) {
        return call("/sandbox/public_token/create", Map.of(
                "institution_id", institutionId,
                "initial_products", List.of("transactions")));
    }

    public JsonNode getAccounts(String accessToken) {
        return call("/accounts/get", Map.of("access_token", accessToken));
    }

    public JsonNode getInstitution(String institutionId) {
        return call("/institutions/get_by_id", Map.of("institution_id", institutionId, "country_codes", countryCodes));
    }

    public JsonNode syncTransactions(String accessToken, String cursor) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("access_token", accessToken);
        if (cursor != null) {
            body.put("cursor", cursor);
        }
        body.put("count", 500);
        return call("/transactions/sync", body);
    }

    public JsonNode removeItem(String accessToken) {
        return call("/item/remove", Map.of("access_token", accessToken));
    }

    private JsonNode call(String path, Map<String, Object> body) {
        if (!isConfigured()) {
            throw new ExternalServiceException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Plaid is not configured: set PLAID_CLIENT_ID and PLAID_SECRET");
        }
        Map<String, Object> authed = new LinkedHashMap<>(body);
        authed.put("client_id", clientId);
        authed.put("secret", secret);
        try {
            return restClient.post()
                    .uri(path)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(authed)
                    .retrieve()
                    .onStatus(HttpStatusCode::isError, (request, response) -> {
                        JsonNode error = jsonMapper.readTree(response.getBody());
                        throw new PlaidApiException(
                                error.path("error_code").asString("UNKNOWN"),
                                error.path("error_message").asString("Plaid request failed"));
                    })
                    .body(JsonNode.class);
        } catch (PlaidApiException e) {
            throw e;
        } catch (RestClientException e) {
            throw new ExternalServiceException(HttpStatus.BAD_GATEWAY, "Could not reach Plaid: " + e.getMessage());
        }
    }

    // A Plaid error response, e.g. ITEM_LOGIN_REQUIRED or INVALID_PUBLIC_TOKEN.
    public static class PlaidApiException extends ExternalServiceException {

        private final String errorCode;

        public PlaidApiException(String errorCode, String message) {
            super(HttpStatus.BAD_GATEWAY, "Plaid error " + errorCode + ": " + message);
            this.errorCode = errorCode;
        }

        public String getErrorCode() {
            return errorCode;
        }
    }
}
