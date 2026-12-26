package com.folio.desk;

import android.app.Activity;
import android.app.AlertDialog;
import android.text.InputType;
import android.text.InputFilter;
import android.view.View;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Button;
import android.content.Intent;
import android.net.Uri;
import android.widget.TextView;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.*;
import java.util.function.Consumer;
import javax.net.ssl.HttpsURLConnection;
import org.json.*;

// A session key is entered in native UI and never crosses the WebView bridge.
final class Gemini {
    private static final String ENDPOINT =
        "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.1-flash-lite:generateContent";
    private final Activity owner;
    private final Consumer<String> send;
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private String key = "";
    private String id;
    private StringBuilder data;
    private AlertDialog prompt;
    private volatile HttpsURLConnection active;
    private volatile int generation;

    Gemini(Activity owner, Consumer<String> send) {
        this.owner = owner;
        this.send = send;
    }

    void receive(String message) {
        if (message.equals("ai:forget")) { key = ""; cancel(); return; }
        if (message.equals("ai:cancel")) { cancel(); return; }
        if (message.startsWith("ai:begin:")) {
            cancel();
            String number = message.substring(9);
            if (!number.matches("[0-9]{1,10}")) return;
            id = number;
            data = new StringBuilder();
        } else if (data != null && message.startsWith("ai:data:")) {
            if (data.length() + message.length() > 2000000) { finish("error:413"); return; }
            data.append(message.substring(8));
        } else if (data != null && message.equals("ai:send")) {
            String body = data.toString();
            data = null;
            try {
                JSONObject request = new JSONObject(body);
                String input = request.getJSONArray("contents").getJSONObject(0)
                    .getJSONArray("parts").getJSONObject(0).getString("text");
                JSONObject doc = new JSONObject(input);
                confirm(body, doc.getString("document").length(), doc.getJSONArray("recent").length());
            } catch (JSONException e) { finish("error:400"); }
        }
    }

    private void confirm(String body, int characters, int recent) {
        int pad = (int)(owner.getResources().getDisplayMetrics().density * 22);
        LinearLayout form = new LinearLayout(owner);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(pad, pad / 2, pad, 0);
        TextView info = new TextView(owner);
        info.setText("Send " + characters + " characters of extracted text, your question"
            + (recent > 0 ? " and " + recent + " recent exchanges" : "")
            + " to Google? The PDF stays on this device. Your API quota and billing apply.");
        form.addView(info);
        EditText input = new EditText(owner);
        input.setHint(key.isEmpty() ? "Gemini API key" : "Use session key or enter a new one");
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD |
            InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        input.setImeOptions(EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        input.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        input.setSaveEnabled(false);
        input.setSingleLine();
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(512)});
        form.addView(input);
        TextView note = new TextView(owner);
        note.setText("Your key stays in memory until you close this document. Only enter a personal key on a trusted device.");
        note.setTextIsSelectable(true);
        form.addView(note);
        if (key.isEmpty()) {
            Button get = new Button(owner);
            get.setText("Get key in Google AI Studio");
            get.setAllCaps(false);
            get.setOnClickListener(v -> {
                try {
                    owner.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://aistudio.google.com/apikey")));
                } catch (android.content.ActivityNotFoundException missing) {
                    note.setText("Open aistudio.google.com/apikey in a browser.");
                }
            });
            form.addView(get);
        }
        ScrollView scroll = new ScrollView(owner);
        scroll.addView(form);
        AlertDialog dialog = new AlertDialog.Builder(owner).setTitle("Ask Gemini")
            .setView(scroll).setPositiveButton("Send",null)
            .setNegativeButton("Cancel",(d,w)->finish("cancel"))
            .setOnCancelListener(d->finish("cancel")).create();
        prompt = dialog;
        dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        dialog.show();
        dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            String value = input.getText().toString().trim();
            if (value.isEmpty()) value = key;
            if (!value.matches("[A-Za-z0-9_.-]{16,512}")) {
                input.setError("Paste your Gemini API key here.");
                return;
            }
            key = value;
            input.setText("");
            dialog.dismiss();
            prompt = null;
            int turn = generation;
            String token = key;
            io.execute(()->request(body, token, turn));
        });
    }

    private void request(String body, String token, int turn) {
        HttpsURLConnection connection = null;
        String reply;
        try {
            connection = (HttpsURLConnection)new URL(ENDPOINT).openConnection();
            active = connection;
            if (turn != generation) return;
            connection.setConnectTimeout(15000);
            connection.setReadTimeout(120000);
            connection.setInstanceFollowRedirects(false);
            connection.setUseCaches(false);
            connection.setDoOutput(true);
            connection.setRequestMethod("POST");
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            connection.setRequestProperty("x-goog-api-key", token);
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            connection.setFixedLengthStreamingMode(bytes.length);
            try (OutputStream out = connection.getOutputStream()) { out.write(bytes); }
            int status = connection.getResponseCode();
            if (status != 200) reply = "error:" + status;
            else try (InputStream in = connection.getInputStream()) {
                ByteArrayOutputStream result = new ByteArrayOutputStream();
                byte[] buffer = new byte[8192];
                int count;
                while ((count = in.read(buffer)) != -1) {
                    if (result.size() + count > 500000) throw new IOException();
                    result.write(buffer,0,count);
                }
                JSONObject json = new JSONObject(result.toString("UTF-8"));
                // Exclude metadata such as thought signatures before crossing the message port.
                JSONArray candidates = json.optJSONArray("candidates");
                if (candidates != null && candidates.length() > 0) {
                    JSONObject content = candidates.getJSONObject(0).optJSONObject("content");
                    JSONArray parts = content == null ? null : content.optJSONArray("parts");
                    if (parts != null) for(int i=0; i<parts.length(); ++i)
                        parts.getJSONObject(i).remove("thoughtSignature");
                }
                reply = json.toString();
                if (reply.length() > 100000) reply = "error:413";
            }
        } catch (SocketTimeoutException timeout) { reply = "error:504"; }
        catch (Exception error) { reply = "error:0"; }
        finally {
            active = null;
            if (connection != null) connection.disconnect();
        }
        final String result = reply;
        owner.runOnUiThread(()->{
            if (turn != generation) return;
            if (result.equals("error:401") || result.equals("error:403")) key = "";
            finish(result);
        });
    }

    private void finish(String value) {
        if (id != null) send.accept("ai:" + id + ":" + value);
        data = null;
        id = null;
        prompt = null;
    }

    private void cancel() {
        ++generation;
        if (prompt != null) prompt.dismiss();
        HttpsURLConnection connection = active;
        if (connection != null) new Thread(connection::disconnect).start();
        finish("cancel");
    }

    void destroy() {
        key = "";
        cancel();
        io.shutdownNow();
    }
}
