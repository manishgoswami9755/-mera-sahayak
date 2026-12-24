package com.manish.sahayak;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.*;
import android.content.pm.ResolveInfo;
import android.database.Cursor;
import android.hardware.camera2.CameraManager;
import android.net.Uri;
import android.os.*;
import android.provider.AlarmClock;
import android.provider.MediaStore;
import android.provider.ContactsContract.CommonDataKinds.Phone;
import android.speech.RecognizerIntent;
import android.speech.tts.TextToSpeech;
import android.telecom.TelecomManager;
import android.telephony.TelephonyManager;
import android.widget.*;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.regex.*;

public class MainActivity extends Activity {
    EditText box;
    TextView status;
    TextToSpeech tts;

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
        Switch auto = new Switch(this);
        auto.setText("आने वाली कॉल अपने-आप उठाएँ");
        SharedPreferences sp = getSharedPreferences("s", 0);
        auto.setChecked(sp.getBoolean("auto", false));
        auto.setOnCheckedChangeListener((v, on) ->
                sp.edit().putBoolean("auto", on).apply());

        mic.setOnClickListener(v -> listen());
        go.setOnClickListener(v -> run(box.getText().toString()));

        l.addView(status);
        l.addView(mic);
        l.addView(box);
        l.addView(go);
        l.addView(auto);
        setContentView(l);

        tts = new TextToSpeech(this, s -> {
            if (s == TextToSpeech.SUCCESS)
                tts.setLanguage(new Locale("hi", "IN"));
        });

        requestPermissions(new String[]{
                Manifest.permission.CALL_PHONE,
                Manifest.permission.READ_CONTACTS,
                Manifest.permission.READ_PHONE_STATE,
                Manifest.permission.ANSWER_PHONE_CALLS}, 1);
    }

    void say(String s) {
        status.setText(s);
        tts.speak(s, TextToSpeech.QUEUE_FLUSH, null, "a");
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
            say("आवाज़ पहचान नहीं मिली");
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

    boolean has(String t, String... words) {
        for (String w : words) if (t.contains(clean(w))) return true;
        return false;
    }

    void run(String text) {
        String t = clean(text);
        int k = t.indexOf(" को ");
        if (k >= 0) {
            String name = t.substring(0, k).trim();
            String rest = t.substring(k + 4);
            String msg = "";
            int m = rest.indexOf(" कि ");
            if (m >= 0) {
                msg = rest.substring(m + 4);
                rest = rest.substring(0, m);
            }
            if (has(rest, "मैसेज", "व्हाट्स", "whatsapp")) {
                find(name, msg, true);
                return;
            }
            if (has(rest, "कॉल", "फोन", "call")) {
                find(name, "", false);
                return;
            }
        }
        if (has(t, "टॉर्च", "torch")) torch(!has(t, "बंद", "off"));
        else if (has(t, "अलार्म", "alarm")) alarm(t);
        else if (has(t, "समय", "टाइम", "कितने बजे"))
            say("अभी " + new SimpleDateFormat("h:mm", Locale.US)
                    .format(new Date()) + " बजे हैं");
        else if (has(t, "खोलो", "खोलें", "चालू करो", "open")) openApp(t);
        else say("यह काम अभी नहीं आता");
    }

    void torch(boolean on) {
        try {
            CameraManager cm = (CameraManager) getSystemService(CAMERA_SERVICE);
            cm.setTorchMode(cm.getCameraIdList()[0], on);
            say(on ? "टॉर्च चालू" : "टॉर्च बंद");
        } catch (Exception e) {
            say("टॉर्च नहीं चली");
        }
    }

    void alarm(String t) {
        for (int d = 0; d < 10; d++)
            t = t.replace((char) ('०' + d), (char) ('0' + d));
        Matcher m = Pattern.compile("(\\d{1,2})(?::(\\d{2}))?").matcher(t);
        if (!m.find()) {
            say("समय भी बोलिए, जैसे 7 बजे का अलार्म");
            return;
        }
        int h = Integer.parseInt(m.group(1));
        int min = m.group(2) == null ? 0 : Integer.parseInt(m.group(2));
        if (has(t, "शाम") && h < 12) h += 12;
        if (has(t, "दोपहर") && h < 6) h += 12;
        if (has(t, "रात")) {
            if (h == 12) h = 0;
            else if (h >= 6 && h < 12) h += 12;
        }
        try {
            startActivity(new Intent(AlarmClock.ACTION_SET_ALARM)
                    .putExtra(AlarmClock.EXTRA_HOUR, h)
                    .putExtra(AlarmClock.EXTRA_MINUTES, min));
            say("अलार्म लगा रहा हूँ");
        } catch (Exception e) {
            say("अलार्म नहीं लगा");
        }
    }

    void openApp(String t) {
        String n = t;
        for (String w : new String[]{"खोलो", "खोलें", "चालू करो", "open", "ऐप"})
            n = n.replace(clean(w), "");
        n = n.trim();
        if (has(n, "कैमरा", "camera")) {
            try {
                startActivity(new Intent(
                        MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA));
            } catch (Exception e) {
                say("कैमरा नहीं खुला");
            }
            return;
        }
        String[][] names = {{"यूट्यूब", "youtube"}, {"व्हाट्स", "whatsapp"},
                {"फेसबुक", "facebook"}, {"क्रोम", "chrome"},
                {"इंस्टा", "instagram"}, {"जीमेल", "gmail"},
                {"प्ले स्टोर", "play store"}, {"मैप", "maps"}};
        for (String[] p : names) if (has(n, p[0])) n = p[1];
        if (n.isEmpty()) {
            say("किस ऐप को खोलूँ?");
            return;
        }
        Intent q = new Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_LAUNCHER);
        for (ResolveInfo r : getPackageManager().queryIntentActivities(q, 0)) {
            String label = clean(r.loadLabel(getPackageManager()).toString());
            if (label.contains(n)) {
                startActivity(getPackageManager().getLaunchIntentForPackage(
                        r.activityInfo.packageName));
                return;
            }
        }
        say("ऐप नहीं मिला: " + n);
    }

    void find(String name, String msg, boolean wa) {
        if (checkSelfPermission(Manifest.permission.READ_CONTACTS) != 0) {
            say("कॉन्टैक्ट की अनुमति दें");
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
            say("कॉन्टैक्ट नहीं मिला: " + name);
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
            say("कॉल की अनुमति दें");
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
            say("WhatsApp नहीं खुला");
        }
    }

    public static class CallReceiver extends BroadcastReceiver {
        @Override
        public void onReceive(Context c, Intent i) {
            if (!"android.intent.action.PHONE_STATE".equals(i.getAction())
                    || !TelephonyManager.EXTRA_STATE_RINGING.equals(
                    i.getStringExtra(TelephonyManager.EXTRA_STATE))
                    || !c.getSharedPreferences("s", 0)
                    .getBoolean("auto", false)) return;
            PendingResult r = goAsync();
            new Handler(Looper.getMainLooper()).postDelayed(() -> {
                try {
                    TelephonyManager tm = (TelephonyManager)
                            c.getSystemService(Context.TELEPHONY_SERVICE);
                    if (tm.getCallState() == TelephonyManager.CALL_STATE_RINGING)
                        ((TelecomManager) c.getSystemService(
                                Context.TELECOM_SERVICE)).acceptRingingCall();
                } catch (SecurityException e) {
                    Toast.makeText(c, "कॉल उठाने की अनुमति दें",
                            Toast.LENGTH_LONG).show();
                }
                r.finish();
            }, 5000);
        }
    }
}
