package com.jp.dshtv;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLDecoder;

/**
 * Phone-side DeepSeek Platform setup.
 *
 * The QR code on the TV's DeepSeek settings page opens http://<tv>:<port>/deepseek
 * on the phone. That page has a link to platform.deepseek.com/api_keys and a
 * form: the API key is posted straight back to this TV, so nothing has to be
 * typed with the remote.
 */
public final class DeepSeekSetup {

    private static final String BALANCE_URL = "https://api.deepseek.com/user/balance";

    private DeepSeekSetup() {
    }

    static Http.Response handle(Context ctx, Http.Request request) {
        if ("POST".equals(request.method) && "/deepseek/save".equals(request.path)) {
            return save(ctx, request);
        }
        return Http.Response.bytes(200, "text/html; charset=utf-8", html("", false).getBytes(Http.UTF8));
    }

    private static Http.Response save(Context ctx, Http.Request request) {
        String key = "";
        try {
            String body = request.body != null ? new String(request.body, Http.UTF8) : "";
            for (String pair : body.split("&")) {
                int eq = pair.indexOf('=');
                if (eq > 0 && "key".equals(pair.substring(0, eq))) {
                    key = URLDecoder.decode(pair.substring(eq + 1), "UTF-8").trim();
                }
            }
        } catch (Throwable ignored) {
        }
        if (key.length() == 0) {
            return Http.Response.bytes(200, "text/html; charset=utf-8",
                    html("Paste your DeepSeek Platform API key first.", false).getBytes(Http.UTF8));
        }
        try {
            String ok = checkBalance(key);
            WhaleConfig.saveDeepseekKey(ctx, key);
            return Http.Response.bytes(200, "text/html; charset=utf-8",
                    html(ok, true).getBytes(Http.UTF8));
        } catch (Exception exc) {
            return Http.Response.bytes(200, "text/html; charset=utf-8",
                    html("Not saved: " + exc.getMessage(), false).getBytes(Http.UTF8));
        }
    }

    private static String checkBalance(String key) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(BALANCE_URL).openConnection();
        conn.setConnectTimeout(10000);
        conn.setReadTimeout(15000);
        conn.setRequestProperty("Authorization", "Bearer " + key);
        conn.setRequestProperty("Accept", "application/json");
        int code = conn.getResponseCode();
        InputStream in = code >= 400 ? conn.getErrorStream() : conn.getInputStream();
        StringBuilder body = new StringBuilder();
        if (in != null) {
            BufferedReader reader = new BufferedReader(new InputStreamReader(in, "UTF-8"));
            String line;
            while ((line = reader.readLine()) != null) {
                body.append(line);
            }
            reader.close();
        }
        if (code == 401 || code == 403) {
            throw new Exception("DeepSeek rejected this key (HTTP " + code + ")");
        }
        if (code != 200) {
            throw new Exception("DeepSeek answered HTTP " + code);
        }
        JSONObject json = new JSONObject(body.toString());
        if (!json.optBoolean("is_available", false)) {
            throw new Exception("this account has no available balance");
        }
        String money = "";
        JSONArray infos = json.optJSONArray("balance_infos");
        if (infos != null && infos.length() > 0) {
            JSONObject info = infos.getJSONObject(0);
            String total = info.optString("total_balance", "");
            String cur = info.optString("currency", "");
            if (total.length() > 0) money = " · " + cur + " " + total + " balance";
        }
        return "Saved on the TV · DeepSeek Platform accepted this key" + money;
    }

    private static String esc(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }

    private static String html(String message, boolean ok) {
        String box = message.length() == 0 ? "" : "<div class=\"" + (ok ? "ok" : "err") + "\">" + esc(message) + "</div>";
        String[] lines = {
            "<!doctype html>",
            "<html><head>",
            "<meta charset=\"utf-8\">",
            "<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">",
            "<title>DeepSeek TV — Connect</title>",
            "<style>",
            "body{margin:0;padding:24px;background:#0b0f1a;color:#e8eaf2;font-family:-apple-system,system-ui,'Segoe UI',sans-serif}",
            "h1{font-size:26px;margin:0 0 4px}.sub{color:#8a93a8;margin:0 0 20px}",
            ".card{background:#141a2a;border:1px solid #2a3348;border-radius:16px;padding:20px}",
            "a.cta{display:block;background:#2f6bff;color:#fff;text-align:center;text-decoration:none;font-weight:600;padding:16px;border-radius:12px;font-size:17px;margin:8px 0 14px}",
            "label{display:block;font-size:12px;letter-spacing:.08em;color:#8a93a8;margin:0 0 8px}",
            "input[type=text]{width:100%;box-sizing:border-box;font:16px ui-monospace,Menlo,monospace;background:#0d1322;border:1px solid #2a3348;border-radius:10px;color:#e8eaf2;padding:14px;margin:0 0 14px}",
            "button{width:100%;background:#2f6bff;border:0;border-radius:12px;color:#fff;font-size:17px;font-weight:600;padding:16px}",
            ".ok{border:1px solid #1e8f5a;background:#0f2a1e;color:#7ee2a8;padding:14px;border-radius:10px;margin:0 0 14px}",
            ".err{border:1px solid #8f2a37;background:#2a1015;color:#ff9aa8;padding:14px;border-radius:10px;margin:0 0 14px}",
            "small{color:#8a93a8;line-height:1.4;display:block;margin-top:14px}",
            "</style></head><body>",
            "<h1>DeepSeek TV</h1>",
            "<p class=\"sub\">Connect DeepSeek Platform</p>",
            box,
            "<div class=\"card\">",
            "<a class=\"cta\" target=\"_blank\" rel=\"noopener\" href=\"https://platform.deepseek.com/api_keys\">Open DeepSeek Platform → API keys</a>",
            "<p>Sign in, create a new API key, copy it, then paste it below.</p>",
            "<label for=\"key\">API KEY</label>",
            "<form method=\"post\" action=\"/deepseek/save\">",
            "<input id=\"key\" name=\"key\" type=\"text\" placeholder=\"sk-...\" autocapitalize=\"off\" autocorrect=\"off\" autocomplete=\"off\" spellcheck=\"false\">",
            "<button type=\"submit\">Save on TV</button>",
            "</form>",
            "<small>The key goes over your home network to this TV only, is stored on it, and is checked against api.deepseek.com.</small>",
            "</div></body></html>"
        };
        StringBuilder sb = new StringBuilder();
        for (String line : lines) {
            sb.append(line);
        }
        return sb.toString();
    }
}
