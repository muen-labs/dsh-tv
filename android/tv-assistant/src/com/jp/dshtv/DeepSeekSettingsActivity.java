package com.jp.dshtv;

import android.app.Activity;
import android.os.Bundle;
import android.view.inputmethod.EditorInfo;
import android.widget.TextView.OnEditorActionListener;
import android.view.KeyEvent;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.widget.ImageView;
import io.nayuki.qrcodegen.QrCode;

import java.util.List;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * DeepSeek Platform account settings.
 *
 * The TV no longer pairs with a Mac. Sign in to DeepSeek Platform on the phone
 * (the QR opens platform.deepseek.com/api_keys), create an API key, then paste
 * it here. The key is checked against DeepSeek's balance endpoint before it is
 * saved.
 */
public class DeepSeekSettingsActivity extends Activity {

    private static final String BALANCE_URL = "https://api.deepseek.com/user/balance";

    private EditText keyInput;
    private TextView status;
    private Button saveButton;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.deepseek_settings);
        String setupUrl = setupUrl();
        if (setupUrl.length() > 0) {
            ImageView qr = (ImageView) findViewById(R.id.ds_qr);
            if (qr != null) {
                qr.setImageBitmap(qrBitmap(setupUrl));
                qr.setContentDescription("Scan to open the DeepSeek setup page: " + setupUrl);
            }
            TextView hint = (TextView) findViewById(R.id.ds_scan_hint);
            if (hint != null) {
                hint.setText("Scan with your phone to open this TV's DeepSeek setup page (" + setupUrl
                        + "). Sign in to DeepSeek Platform there, create an API key, paste it on the phone and save — no typing on the TV.");
            }
        }

        keyInput = (EditText) findViewById(R.id.ds_api_key);
        status = (TextView) findViewById(R.id.ds_status);
        saveButton = (Button) findViewById(R.id.btn_ds_save);
        Button removeButton = (Button) findViewById(R.id.btn_ds_remove);
        Button backButton = (Button) findViewById(R.id.btn_ds_back);

        // An EditText consumes D-pad arrows; hand focus to the buttons instead.
        keyInput.setOnKeyListener(new View.OnKeyListener() {
            @Override
            public boolean onKey(View v, int keyCode, KeyEvent event) {
                if (event.getAction() == KeyEvent.ACTION_DOWN
                        && (keyCode == KeyEvent.KEYCODE_DPAD_DOWN || keyCode == KeyEvent.KEYCODE_DPAD_RIGHT)) {
                    saveButton.requestFocus();
                    return true;
                }
                return false;
            }
        });
        keyInput.setOnEditorActionListener(new OnEditorActionListener() {
            @Override
            public boolean onEditorAction(TextView v, int actionId, android.view.KeyEvent event) {
                if (actionId == EditorInfo.IME_ACTION_DONE) {
                    verifyAndSave();
                    return true;
                }
                return false;
            }
        });

        String saved = WhaleConfig.deepseekKey(this);
        if (saved.length() > 0) {
            keyInput.setText(saved);
            setStatus("Saved. Press Save & verify to check this key again.", false);
        } else {
            setStatus("No API key yet. Scan the QR, sign in to DeepSeek Platform, create a key and paste it here.", false);
        }

        saveButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                verifyAndSave();
            }
        });
        removeButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                WhaleConfig.clearDeepseekKey(DeepSeekSettingsActivity.this);
                keyInput.setText("");
                setStatus("API key removed.", false);
            }
        });
        backButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });
    }

    private void setStatus(String text, boolean ok) {
        status.setText(text);
        status.setTextColor(getColor(ok ? R.color.success : R.color.muted_foreground));
    }

    private void verifyAndSave() {
        final String key = keyInput.getText().toString().trim();
        if (key.length() == 0) {
            setStatus("Paste your DeepSeek Platform API key first.", false);
            return;
        }
        setStatus("Checking the key with DeepSeek Platform...", false);
        saveButton.setEnabled(false);
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    final String ok = checkBalance(key);
                    WhaleConfig.saveDeepseekKey(DeepSeekSettingsActivity.this, key);
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            saveButton.setEnabled(true);
                            setStatus(ok, true);
                        }
                    });
                } catch (final Exception exc) {
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            saveButton.setEnabled(true);
                            setStatus("Not saved: " + exc.getMessage(), false);
                        }
                    });
                }
            }
        }).start();
    }

    @Override
    protected void onResume() {
        super.onResume();
        String saved = WhaleConfig.deepseekKey(this);
        if (saved.length() > 0 && !saved.equals(keyInput.getText().toString().trim())) {
            keyInput.setText(saved);
            setStatus("Saved on this TV from the phone. Press Save & verify to check it again.", false);
        }
    }

    /** URL the TV's QR opens: the phone page served by the bridge. */
    private String setupUrl() {
        List<String> addresses = ApiHandler.ips();
        String ip = "";
        for (String a : addresses) {
            if (a.startsWith("192.168.") || a.startsWith("10.")) { ip = a; break; }
        }
        if (ip.length() == 0 && !addresses.isEmpty()) ip = addresses.get(0);
        if (ip.length() == 0) return "";
        return "http://" + ip + ":" + BridgeService.port(this) + "/deepseek";
    }

    private Bitmap qrBitmap(String text) {
        QrCode qr = QrCode.encodeText(text, QrCode.Ecc.MEDIUM);
        int n = qr.size;
        int scale = 6, border = 4;
        int px = (n + border * 2) * scale;
        Bitmap bmp = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
        for (int y = 0; y < px; y++) {
            for (int x = 0; x < px; x++) {
                int mx = x / scale - border, my = y / scale - border;
                boolean dark = mx >= 0 && my >= 0 && mx < n && my < n && qr.getModule(mx, my);
                bmp.setPixel(x, y, dark ? Color.BLACK : Color.WHITE);
            }
        }
        return bmp;
    }

    /** GET /user/balance with this key; returns the success text. */
    private String checkBalance(String key) throws Exception {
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
        return "Connected · DeepSeek Platform accepted this key" + money;
    }
}