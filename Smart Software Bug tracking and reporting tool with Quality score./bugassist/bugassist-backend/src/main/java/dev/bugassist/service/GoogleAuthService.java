package dev.bugassist.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.bugassist.exception.ApiException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

// Extra: Google sign-in.
// verifies a Google Sign-In ID token. The frontend gets the token from Google Identity
// Services and posts it here; we ask Google's tokeninfo endpoint to validate it (signature,
// expiry) and hand back the claims, then we check the audience matches OUR client id.
// Needs bugassist.google.client-id set (GOOGLE_CLIENT_ID env) - off until then.
@Service
public class GoogleAuthService {

    private static final String TOKENINFO = "https://oauth2.googleapis.com/tokeninfo?id_token=";

    private final String clientId;
    private final ObjectMapper mapper;
    private final HttpClient http = HttpClient.newHttpClient();

    public GoogleAuthService(@Value("${bugassist.google.client-id:}") String clientId, ObjectMapper mapper) {
        this.clientId = clientId == null ? "" : clientId.trim();
        this.mapper = mapper;
    }

    public boolean isConfigured() { return !clientId.isBlank(); }

    public record GoogleUser(String email, String name) { }

    // Extra: Google sign-in - ask Google's tokeninfo to validate the token, then make sure
    // the audience is MY client id so someone can't reuse a token from another app.
    public GoogleUser verify(String idToken) {
        if (!isConfigured()) {
            throw ApiException.badRequest("Google sign-in is not configured on the server.");
        }
        if (idToken == null || idToken.isBlank()) {
            throw ApiException.badRequest("Missing Google credential.");
        }
        JsonNode claims;
        try {
            HttpRequest req = HttpRequest.newBuilder(
                            URI.create(TOKENINFO + URLEncoder.encode(idToken, StandardCharsets.UTF_8)))
                    .timeout(Duration.ofSeconds(10)).GET().build();
            HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() != 200) {
                throw ApiException.unauthorized("Google could not verify that sign-in. Please try again.");
            }
            claims = mapper.readTree(resp.body());
        } catch (ApiException e) {
            throw e;
        } catch (Exception e) {
            throw ApiException.unauthorized("Could not reach Google to verify the sign-in. Please try again.");
        }

        // the token must have been minted for THIS app, not some other Google client
        if (!clientId.equals(claims.path("aud").asText(""))) {
            throw ApiException.unauthorized("This Google sign-in was issued for a different application.");
        }
        String email = claims.path("email").asText("").toLowerCase();
        boolean emailVerified = "true".equalsIgnoreCase(claims.path("email_verified").asText("false"));
        if (email.isBlank() || !emailVerified) {
            throw ApiException.unauthorized("Your Google account email could not be verified.");
        }
        String name = claims.path("name").asText("");
        if (name.isBlank()) {
            int at = email.indexOf('@');
            name = at > 0 ? email.substring(0, at) : email;
        }
        return new GoogleUser(email, name);
    }
}
