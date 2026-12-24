package com.manish.sahayak;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.provider.ContactsContract.CommonDataKinds.Phone;
import android.speech.RecognizerIntent;
import android.widget.*;
import java.util.ArrayList;

public class MainActivity extends Activity {
    EditText box;
    TextView status;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(40, 120, 40, 40);

        status = new TextView(this);
        status.setTextSize(20);
        status.setText("बोलिए: माँ को कॉल करो");
        box = new EditText(this);
        box.setHint("या यहाँ लिखिए");
        Button mic = new Button(this);
        mic.setText("🎤 बोलें");
        Button go = new Button(this);
        go.setText("चलाएँ");

        mic.setOnClickListener(v -> listen());
        go.setOnClickListener(v -> run(box.getText().toString()));

        l.addView(status);
        l.addView(mic);
        l.addView(box);
        l.addView(go);
        setContentView(l);

        requestPermissions(new String[]{
                Manifest.permission.CALL_PHONE,
                Manifest.permission.READ_CONTACTS}, 1);
    }

    void listen() {
        Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "hi-IN");
        i.putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true);
        try {
            startActivityForResult(i, 2);
        } catch (Exception e) {
            status.setText("आवाज़ पहचान नहीं मिली, लिखकर चलाएँ");
        }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        if (req == 2 && res == RESULT_OK && data != null) {
            ArrayList<String> r = data.getStringArrayListExtra(
                    RecognizerIntent.EXTRA_RESULTS);
            if (r != null && !r.isEmpty()) {
                box.setText(r.get(0));
                run(r.get(0));
            }
        }
    }

    String clean(String s) {
        return s.replace("\u093C", "").replace("\u0901", "\u0902")
                .toLowerCase().trim();
    }

    void run(String text) {
        String t = clean(text);
        int k = t.indexOf(" को ");
        if (k < 0) {
            status.setText("ऐसे बोलें: राहुल को कॉल करो");
            return;
        }
        String name = t.substring(0, k).trim();
        String rest = t.substring(k + 4);
        String msg = "";
        int m = rest.indexOf(" कि ");
        if (m >= 0) {
            msg = rest.substring(m + 4);
            rest = rest.substring(0, m);
        }
        boolean wa = rest.contains("मैसेज") || rest.contains("सएप")
                || rest.contains("whatsapp");
        boolean call = rest.contains("कॉल") || rest.contains("फोन")
                || rest.contains("call");
        if (wa) find(name, msg, true);
        else if (call) find(name, "", false);
        else status.setText("यह काम अभी नहीं आता");
    }

    void find(String name, String msg, boolean wa) {
        if (checkSelfPermission(Manifest.permission.READ_CONTACTS) != 0) {
            status.setText("कॉन्टैक्ट की अनुमति दें");
            return;
        }
        ArrayList<String> labels = new ArrayList<>();
        ArrayList<String> numbers = new ArrayList<>();
        Cursor c = getContentResolver().query(Phone.CONTENT_URI,
                new String[]{Phone.DISPLAY_NAME, Phone.NUMBER},
                null, null, null);
        while (c != null && c.moveToNext()) {
            String n = c.getString(0);
            String p = c.getString(1);
            if (n != null && p != null && clean(n).contains(name)) {
                labels.add(n + "\n" + p);
                numbers.add(p);
            }
        }
        if (c != null) c.close();
        if (numbers.isEmpty()) {
            status.setText("कॉन्टैक्ट नहीं मिला: " + name);
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle(wa ? "किसे मैसेज करें?" : "किसे कॉल करें?")
                .setItems(labels.toArray(new String[0]), (d, i) -> {
                    if (wa) whatsapp(numbers.get(i), msg);
                    else call(numbers.get(i));
                })
                .show();
    }

    void call(String number) {
        if (checkSelfPermission(Manifest.permission.CALL_PHONE) != 0) {
            status.setText("कॉल की अनुमति दें");
            return;
        }
        startActivity(new Intent(Intent.ACTION_CALL,
                Uri.parse("tel:" + Uri.encode(number))));
    }

    void whatsapp(String number, String msg) {
        String n = number.replaceAll("[^0-9]", "");
        if (n.length() == 11 && n.startsWith("0")) n = n.substring(1);
        if (n.length() == 10) n = "91" + n;
        Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(
                "https://wa.me/" + n + "?text=" + Uri.encode(msg)));
        i.setPackage("com.whatsapp");
        try {
            startActivity(i);
        } catch (Exception e) {
            status.setText("WhatsApp नहीं खुला");
        }
    }
}
