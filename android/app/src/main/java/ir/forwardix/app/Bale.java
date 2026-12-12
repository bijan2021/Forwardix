package ir.forwardix.app;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import javax.net.ssl.HttpsURLConnection;
import org.json.JSONException;
import org.json.JSONObject;

final class Bale {
    enum Result { SENT, RETRY, REJECTED, UNKNOWN }

    static Result send(String token, String group, String message) {
        if (!Settings.validToken(token) || !Settings.validChat(group) || message.isEmpty()) return Result.REJECTED;
        HttpsURLConnection connection = null;
        boolean requestStarted = false;
        try {
            byte[] payload = new JSONObject().put("chat_id", Long.parseLong(group)).put("text", message)
                    .toString().getBytes(StandardCharsets.UTF_8);
            connection = (HttpsURLConnection) new URL("https://tapi.bale.ai/bot" + token + "/sendMessage").openConnection();
            connection.setInstanceFollowRedirects(false);
            connection.setRequestMethod("POST");
            connection.setConnectTimeout(10000);
            connection.setReadTimeout(10000);
            connection.setDoOutput(true);
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            connection.setFixedLengthStreamingMode(payload.length);
            connection.connect();
            try (OutputStream out = connection.getOutputStream()) {
                requestStarted = true;
                out.write(payload);
            }
            int code = connection.getResponseCode();
            if (code == 429) return Result.RETRY;
            if (code >= 400 && code < 500) return Result.REJECTED;
            if (code < 200 || code >= 300) return Result.UNKNOWN;
            try (InputStream in = connection.getInputStream(); ByteArrayOutputStream response = new ByteArrayOutputStream()) {
                byte[] buffer = new byte[2048];
                for (int size; (size = in.read(buffer)) != -1;) {
                    response.write(buffer, 0, size);
                    if (response.size() > 65536) return Result.UNKNOWN;
                }
                JSONObject body = new JSONObject(response.toString("UTF-8"));
                if (body.optBoolean("ok")) return Result.SENT;
                return body.optInt("error_code") == 429 ? Result.RETRY : Result.REJECTED;
            }
        } catch (IOException failure) {
            return requestStarted ? Result.UNKNOWN : Result.RETRY;
        } catch (JSONException failure) {
            return requestStarted ? Result.UNKNOWN : Result.REJECTED;
        } catch (NumberFormatException failure) {
            return Result.REJECTED;
        } finally {
            if (connection != null) connection.disconnect();
        }
    }
}
