package com.example.rosinready;

import android.app.AlertDialog;
import android.app.Dialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextWatcher;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.text.util.Linkify;
import android.util.Base64;
import android.view.View;
import android.view.Window;
import android.widget.*;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.*;
import java.net.HttpURLConnection;
import java.net.SocketTimeoutException;
import java.net.URL;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends AppCompatActivity {

    private LinearLayout layoutApiKeySection, layoutLoading, pageHydration, pagePressing, pageCuring;
    private Button btnTabHydrate, btnTabPress, btnTabCure, btnRunAssessment;
    private EditText etApiKey, etSmellProfile, etWeight, etDiameter;
    private EditText etLogStartRh, etLogActiveHydrateHrs, etLogEqualizeHrs;
    private EditText etPressSubWeight, etLogMicron, etLogPressTemp, etLogPressPsi, etLogPressTime;
    private EditText etVirginYield, etSecondYield, etActualColor;
    private EditText etLogCureTier, etLogCureHours, etLogCureResult;
    private CheckBox cbVacPacked, cbCanHydrate, cbUnlockApiKey;
    private RadioGroup rgMoisture, rgOfflineVisual;
    private SeekBar sbTerps;
    private TextView tvTerpLabel, tvResults, tvBatchTrackerStatus, tvPressGuidance, tvCureGuidance;
    private ImageView ivWholeBud, ivSplitBud;
    private String base64Whole = null, base64Split = null;
    private int pickingTarget = 1;
    private double activeBatchTotalGrams = 0.0;
    private double pressedSoFarGrams = 0.0;
    private boolean suppressWeightAlert = false;

    private SharedPreferences prefs;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    private final ActivityResultLauncher<Intent> imagePickerLauncher = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(),
            result -> {
                if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                    Uri uri = result.getData().getData();
                    if (uri != null) {
                        try {
                            InputStream is = getContentResolver().openInputStream(uri);
                            Bitmap bitmap = BitmapFactory.decodeStream(is);
                            Bitmap scaled = scaleBitmap(bitmap, 1024);
                            String encoded = encodeToBase64(scaled);
                            if (pickingTarget == 1) {
                                base64Whole = encoded;
                                ivWholeBud.setImageBitmap(scaled);
                            } else {
                                base64Split = encoded;
                                ivSplitBud.setImageBitmap(scaled);
                            }
                        } catch (Exception e) {
                            Toast.makeText(this, "Image error: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                        }
                    }
                }
            }
    );

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        prefs = getSharedPreferences("RosinReadyPrefs", MODE_PRIVATE);

        if (!prefs.contains("calibrated_batches")) {
            seedInitialHistory();
        }

        bindViews();
        setupApiKeyGuard();
        setupTabsAndMenu();
        setupTerpSlider();
        setupSubBatchWatcher();
        restoreBatchDraft();
    }
    private void seedInitialHistory() {
        String seedBatch =
                "- Batch 1: 6.0g (Rehydrated vac-pack, Terps 2.4/5, yellow core) -> 1st (83C/800 bag PSI): 0.73g, 2nd (91C/1000 bag PSI): 0.27g | Clean golden 1st, dark 2nd.\n" +
                "- Batch 2: 6.4g (Rehydrated 10mm vac-pack, Terps 2.8/5) -> 1st (37u bag, 83C/800 bag PSI): 1.05g, 2nd (83C/1600 bag PSI): 0.20g | Clean golden both presses.\n" +
                "- Batch 3: 5.8g (StarDawg, Boveda 62%, Terps 3.3/5) -> 1st (37u bag, ~80C/800 bag PSI, ~105-120s short cycle): 1.10g, 2nd (~1000 bag PSI / 2000 gauge PSI): 0.17g | Lovely golden translucent honey.\n" +
                "- Batch 4: 6.0g (StarDawg, Boveda 62%, Terps 3.3/5) -> 1st (37u bag, ~80C/800 bag PSI, ~105-120s short cycle): 1.12g, 2nd (~1000 bag PSI / 2000 gauge PSI): 0.17g | Clean golden-amber honey, cured into velvety golden badder.\n" +
                "- Batch 5: 13.0g split into two 6.5g bags (StarDawg, Boveda 62%, Terps 3.3/5) -> 1st (37u bag, ~80C/800 bag PSI): 2.30g, 2nd (~1000 bag PSI / 2000 gauge PSI): 0.47g | Thick golden-amber sap/batter.\n" +
                "- Batch 6 (28g Run Press 1): 5.0g test from 28g dense smalls (<=10mm, 6.0h active Hydrostone/4 charges + 16.5h Boveda 62%) -> 1st: 0.78g (15.60%), 2nd: 0.14g (2.80%) = 18.40% | Unseeded 0.78g 38C 2.5h + 25m cool + whip = creamy badder.\n" +
                "- Batch 7 (28g Run Press 2): 6.0g de-stemmed from 28g dense smalls (62% RH) -> 1st: 1.00g (16.67%), 2nd: 0.14g (2.33%) = 19.00% | De-stemmed bonus +0.84%.\n" +
                "- Batch 8 (28g Run Press 3): 6.0g whole <=10mm w/ stems from 28g dense smalls (62% RH) -> 1st: 0.95g (15.83%), 2nd: 0.14g (2.33%) = 18.17% | Seeded 2.73g 38C ~5.25h degas + 25m cool + slow fold = bubble-free budder.";
        prefs.edit().putString("calibrated_batches", seedBatch).apply();
    }
    private void bindViews() {
        layoutApiKeySection = findViewById(R.id.layoutApiKeySection);
        layoutLoading = findViewById(R.id.layoutLoading);
        pageHydration = findViewById(R.id.pageHydration);
        pagePressing = findViewById(R.id.pagePressing);
        pageCuring = findViewById(R.id.pageCuring);

        btnTabHydrate = findViewById(R.id.btnTabHydrate);
        btnTabPress = findViewById(R.id.btnTabPress);
        btnTabCure = findViewById(R.id.btnTabCure);
        btnRunAssessment = findViewById(R.id.btnRunAssessment);

        etApiKey = findViewById(R.id.etApiKey);
        cbUnlockApiKey = findViewById(R.id.cbUnlockApiKey);
        etSmellProfile = findViewById(R.id.etSmellProfile);
        etWeight = findViewById(R.id.etWeight);
        etDiameter = findViewById(R.id.etDiameter);

        etLogStartRh = findViewById(R.id.etLogStartRh);
        etLogActiveHydrateHrs = findViewById(R.id.etLogActiveHydrateHrs);
        etLogEqualizeHrs = findViewById(R.id.etLogEqualizeHrs);

        etPressSubWeight = findViewById(R.id.etPressSubWeight);
        etLogMicron = findViewById(R.id.etLogMicron);
        etLogPressTemp = findViewById(R.id.etLogPressTemp);
        etLogPressPsi = findViewById(R.id.etLogPressPsi);
        etLogPressTime = findViewById(R.id.etLogPressTime);
        etVirginYield = findViewById(R.id.etVirginYield);
        etSecondYield = findViewById(R.id.etSecondYield);
        etActualColor = findViewById(R.id.etActualColor);

        etLogCureTier = findViewById(R.id.etLogCureTier);
        etLogCureHours = findViewById(R.id.etLogCureHours);
        etLogCureResult = findViewById(R.id.etLogCureResult);

        cbVacPacked = findViewById(R.id.cbVacPacked);
        cbCanHydrate = findViewById(R.id.cbCanHydrate);
        rgMoisture = findViewById(R.id.rgMoisture);
        rgOfflineVisual = findViewById(R.id.rgOfflineVisual);
        sbTerps = findViewById(R.id.sbTerps);
        tvTerpLabel = findViewById(R.id.tvTerpLabel);
        tvResults = findViewById(R.id.tvResults);
        tvBatchTrackerStatus = findViewById(R.id.tvBatchTrackerStatus);
        tvPressGuidance = findViewById(R.id.tvPressGuidance);
        tvCureGuidance = findViewById(R.id.tvCureGuidance);
        ivWholeBud = findViewById(R.id.ivWholeBud);
        ivSplitBud = findViewById(R.id.ivSplitBud);
    }
    private void setupApiKeyGuard() {
        String savedKey = prefs.getString("gemini_api_key", "");
        etApiKey.setText(savedKey);
        if (!savedKey.isEmpty()) {
            layoutApiKeySection.setVisibility(View.GONE);
            cbUnlockApiKey.setVisibility(View.VISIBLE);
            cbUnlockApiKey.setChecked(false);
            etApiKey.setEnabled(false);
            etApiKey.setAlpha(0.5f);
        } else {
            cbUnlockApiKey.setVisibility(View.GONE);
            etApiKey.setEnabled(true);
            etApiKey.setAlpha(1.0f);
        }

        cbUnlockApiKey.setOnCheckedChangeListener((btn, checked) -> {
            if (checked) {
                new AlertDialog.Builder(this)
                        .setTitle("Unlock Saved API Key?")
                        .setMessage("Replacing your working Gemini API key with an invalid or misconfigured key will stop online AI photo scans from working until a valid key is entered. Do you want to unlock and edit your API key?")
                        .setPositiveButton("Yes, Unlock", (d, w) -> {
                            etApiKey.setEnabled(true);
                            etApiKey.setAlpha(1.0f);
                            etApiKey.requestFocus();
                        })
                        .setNegativeButton("Cancel", (d, w) -> cbUnlockApiKey.setChecked(false))
                        .setCancelable(false)
                        .show();
            } else {
                etApiKey.setEnabled(false);
                etApiKey.setAlpha(0.5f);
            }
        });

        findViewById(R.id.btnSaveApiKey).setOnClickListener(v -> {
            String key = etApiKey.getText().toString().trim();
            if (key.isEmpty()) {
                Toast.makeText(this, "Enter an API key first", Toast.LENGTH_SHORT).show();
                return;
            }
            prefs.edit().putString("gemini_api_key", key).apply();
            cbUnlockApiKey.setVisibility(View.VISIBLE);
            cbUnlockApiKey.setChecked(false);
            etApiKey.setEnabled(false);
            etApiKey.setAlpha(0.5f);
            layoutApiKeySection.setVisibility(View.GONE);
            Toast.makeText(this, "API key saved & locked safely.", Toast.LENGTH_SHORT).show();
        });

        findViewById(R.id.btnFirstTimeSetup).setOnClickListener(v -> showFirstTimeSetupDialog());
    }
    private void setupTabsAndMenu() {
        btnTabHydrate.setOnClickListener(v -> switchTab(1));
        btnTabPress.setOnClickListener(v -> switchTab(2));
        btnTabCure.setOnClickListener(v -> switchTab(3));

        findViewById(R.id.btnWholeBud).setOnClickListener(v -> { pickingTarget = 1; openGallery(); });
        findViewById(R.id.btnSplitBud).setOnClickListener(v -> { pickingTarget = 2; openGallery(); });
        btnRunAssessment.setOnClickListener(v -> runAssessment());
        findViewById(R.id.btnLogHydration).setOnClickListener(v -> logHydrationRun());
        findViewById(R.id.btnLogOutcome).setOnClickListener(v -> savePressOutcome());
        findViewById(R.id.btnDeleteLastEntry).setOnClickListener(v -> confirmDeleteLastEntry());
        findViewById(R.id.btnLogCure).setOnClickListener(v -> logCureRun());

        findViewById(R.id.btnMenu).setOnClickListener(v -> {
            String[] options = {
                    "1. First-Time Setup & Photo Guide",
                    "2. Change / Update Gemini API Key",
                    "3. Pressing, Hydration & Cure Guide",
                    "4. DIY Formulas & Physics Reference",
                    "5. Useful Links & Tools Directory",
                    "6. Factory Reset AI Training Data"
            };
            new AlertDialog.Builder(this)
                    .setTitle("Rosin Ready Menu")
                    .setItems(options, (d, which) -> {
                        if (which == 0) showFirstTimeSetupDialog();
                        else if (which == 1) openApiKeyEditor();
                        else if (which == 2) showGuideDialog("PRESSING, HYDRATION & CURE GUIDE", getFullSopGuideText());
                        else if (which == 3) showGuideDialog("DIY FORMULAS & PHYSICS REFERENCE", getDiyFormulasText());
                        else if (which == 4) showGuideDialog("USEFUL LINKS & TOOLS DIRECTORY", getLinksDirectoryText());
                        else if (which == 5) confirmFactoryReset();
                    })
                    .show();
        });
    }

    private void switchTab(int tab) {
        pageHydration.setVisibility(tab == 1 ? View.VISIBLE : View.GONE);
        pagePressing.setVisibility(tab == 2 ? View.VISIBLE : View.GONE);
        pageCuring.setVisibility(tab == 3 ? View.VISIBLE : View.GONE);

        btnTabHydrate.setBackgroundTintList(android.content.res.ColorStateList.valueOf(tab == 1 ? 0xFFFFFFFF : 0xFF0D47A1));
        btnTabHydrate.setTextColor(tab == 1 ? 0xFF1565C0 : 0xFFFFFFFF);
        btnTabPress.setBackgroundTintList(android.content.res.ColorStateList.valueOf(tab == 2 ? 0xFFFFFFFF : 0xFF0D47A1));
        btnTabPress.setTextColor(tab == 2 ? 0xFF1565C0 : 0xFFFFFFFF);
        btnTabCure.setBackgroundTintList(android.content.res.ColorStateList.valueOf(tab == 3 ? 0xFFFFFFFF : 0xFF0D47A1));
        btnTabCure.setTextColor(tab == 3 ? 0xFF1565C0 : 0xFFFFFFFF);
    }

    private void openApiKeyEditor() {
        switchTab(1);
        layoutApiKeySection.setVisibility(View.VISIBLE);
        String savedKey = prefs.getString("gemini_api_key", "");
        if (!savedKey.isEmpty()) {
            cbUnlockApiKey.setVisibility(View.VISIBLE);
            cbUnlockApiKey.setChecked(false);
            etApiKey.setEnabled(false);
            etApiKey.setAlpha(0.5f);
        }
    }
    private void setupSubBatchWatcher() {
        etPressSubWeight.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override
            public void afterTextChanged(Editable s) {
                if (suppressWeightAlert) return;
                double entered = parseDoubleOrDefault(s.toString(), 0.0);
                if (entered <= 0.0 || activeBatchTotalGrams <= 0.0) return;

                double projectedTotal = pressedSoFarGrams + entered;
                if (projectedTotal >= activeBatchTotalGrams) {
                    String msg = String.format(Locale.US,
                            "Including this %.2fg entry, your cumulative pressed total is %.2fg — which meets or exceeds the %.2fg starting batch weight you entered for hydration.\n\nIs this still the same batch?",
                            entered, projectedTotal, activeBatchTotalGrams);
                    new AlertDialog.Builder(MainActivity.this)
                            .setTitle("Cumulative Batch Weight Reached")
                            .setMessage(msg)
                            .setPositiveButton("Yes, Same Batch", (d, w) -> {})
                            .setNegativeButton("No, New Batch", (d, w) -> showBatchCleanupChoices())
                            .setCancelable(false)
                            .show();
                }
            }
        });
    }

    private void showBatchCleanupChoices() {
        suppressWeightAlert = true;
        etPressSubWeight.setText("");
        suppressWeightAlert = false;

        String[] choices = {
                "Start New Batch (Keep Saved History)",
                "Delete Only the Last Saved Entry from AI Memory",
                "Delete Entire Batch & All Linked Runs from AI Memory"
        };
        new AlertDialog.Builder(this)
                .setTitle("New Batch & Memory Cleanup")
                .setItems(choices, (d, which) -> {
                    if (which == 0) {
                        pressedSoFarGrams = 0.0;
                        activeBatchTotalGrams = 0.0;
                        updateBatchTrackerLabel();
                        switchTab(1);
                    } else if (which == 1) {
                        deleteLastHistoryLine();
                    } else if (which == 2) {
                        deleteCurrentBatchFromHistory();
                    }
                })
                .show();
    }

    private void updateBatchTrackerLabel() {
        double rem = Math.max(0.0, activeBatchTotalGrams - pressedSoFarGrams);
        tvBatchTrackerStatus.setText(String.format(Locale.US,
                "Hydrated Batch: %.1fg | Pressed So Far: %.1fg | Remaining: %.1fg",
                activeBatchTotalGrams, pressedSoFarGrams, rem));
    }
    private void runAssessment() {
        String apiKey = etApiKey.getText().toString().trim();
        if (!apiKey.isEmpty()) {
            prefs.edit().putString("gemini_api_key", apiKey).apply();
            layoutApiKeySection.setVisibility(View.GONE);
        }

        int moistureOpt = getSelectedMoistureOption();
        double terps = 1.0 + (sbTerps.getProgress() / 10.0);
        boolean isVacPacked = cbVacPacked.isChecked();
        boolean canHydrate = cbCanHydrate.isChecked();
        String smell = etSmellProfile.getText().toString().trim();
        double batchWeight = parseDoubleOrDefault(etWeight.getText().toString(), 6.0);
        double diameter = parseDoubleOrDefault(etDiameter.getText().toString(), 10.0);

        activeBatchTotalGrams = batchWeight;
        updateBatchTrackerLabel();

        boolean canRunOnlineAi = isNetworkAvailable() && !apiKey.isEmpty() && base64Whole != null && base64Split != null;
        if (!canRunOnlineAi) {
            runOfflineFallback(moistureOpt, terps, batchWeight, diameter, canHydrate,
                    !isNetworkAvailable() ? "Offline mode active (no internet connection)." :
                    apiKey.isEmpty() ? "Offline visual fallback used (no API key entered)." :
                    "Offline visual fallback used (attach both Whole & Inner Core photos for AI scan).");
            return;
        }

        layoutLoading.setVisibility(View.VISIBLE);
        btnRunAssessment.setEnabled(false);

        executor.execute(() -> {
            try {
                String responseText = callGeminiVisionWithRetry(apiKey, moistureOpt, terps, isVacPacked, smell, batchWeight, diameter);
                String finalReport = processEngineMathAndBuildReport(responseText, moistureOpt, terps, batchWeight, diameter, canHydrate);
                runOnUiThread(() -> {
                    layoutLoading.setVisibility(View.GONE);
                    btnRunAssessment.setEnabled(true);
                    renderFormattedReport(finalReport);
                    saveBatchDraft();
                });
            } catch (GeminiHttpException ghe) {
                runOnUiThread(() -> {
                    layoutLoading.setVisibility(View.GONE);
                    btnRunAssessment.setEnabled(true);
                    boolean isAuth = (ghe.code == 400 || ghe.code == 401 || ghe.code == 403)
                            || (ghe.body != null && ghe.body.contains("API_KEY"));
                    if (isAuth) {
                        openApiKeyEditor();
                        tvResults.setText("API Key rejected (HTTP " + ghe.code + "). Unlock and check your key above.");
                    } else {
                        layoutApiKeySection.setVisibility(View.GONE);
                        tvResults.setText("Gemini server busy after 3 retries (HTTP " + ghe.code + "). Your API key is safe—try again shortly or during off-peak hours.");
                    }
                    saveBatchDraft();
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    layoutLoading.setVisibility(View.GONE);
                    btnRunAssessment.setEnabled(true);
                    layoutApiKeySection.setVisibility(View.GONE);
                    if (e instanceof UnknownHostException || e instanceof SocketTimeoutException || e instanceof IOException) {
                        runOfflineFallback(moistureOpt, terps, batchWeight, diameter, canHydrate,
                                "DNS / Wi-Fi drop detected—automatically switched to Offline Visual Selector.");
                    } else {
                        tvResults.setText("Scan interrupted: " + e.getMessage());
                        saveBatchDraft();
                    }
                });
            }
        });
    }

    private String callGeminiVisionWithRetry(String apiKey, int moistureOpt, double terps, boolean isVac,
                                             String smell, double weight, double diameter) throws Exception {
        int maxAttempts = 3;
        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            try {
                return callGeminiVisionOnce(apiKey, moistureOpt, terps, isVac, smell, weight, diameter);
            } catch (GeminiHttpException ghe) {
                if ((ghe.code == 503 || ghe.code == 429) && attempt < maxAttempts) {
                    Thread.sleep(4000L * attempt);
                } else {
                    throw ghe;
                }
            }
        }
        throw new GeminiHttpException(503, "Service unavailable");
    }
    private static class GeminiHttpException extends Exception {
        final int code;
        final String body;
        GeminiHttpException(int code, String body) { super("HTTP " + code); this.code = code; this.body = body; }
    }

    private String callGeminiVisionOnce(String apiKey, int moistureOpt, double terps, boolean isVac,
                                        String smell, double weight, double diameter) throws Exception {
        String baseHost = "https://" + "generativelanguage." + "googleapis.com";
        String apiPath = "/v1beta/models/gemini-3.8-flash:generateContent";
        URL url = new URL(baseHost + apiPath);

        HttpURLConnection conn = (HttpURLConnection) url.openConnection();
        conn.setRequestMethod("POST");
        conn.setConnectTimeout(25000);
        conn.setReadTimeout(120000);
        conn.setRequestProperty("Content-Type", "application/json");
        conn.setRequestProperty("x-goog-api-key", apiKey);
        conn.setDoOutput(true);

        String history = prefs.getString("calibrated_batches", "");
        String prompt = "You are a botanical solventless rosin extraction & moisture analyst. Inspect the Whole Flower and Inner Core photos. " +
                "Return ONLY valid JSON with keys: genetic_head_score (1-10), post_harvest_score (1-10), structure_score (1-10), head_analysis (string). " +
                "Context: BatchWeight=" + weight + "g, Width=" + diameter + "mm, MoistureTier=" + moistureOpt + "/5, Terps=" + terps + "/5, Compressed=" + isVac +
                ", Aroma=" + smell + ".\nCalibrated History:\n" + history;

        JSONArray parts = new JSONArray().put(new JSONObject().put("text", prompt));
        parts.put(new JSONObject().put("inline_data", new JSONObject().put("mime_type", "image/jpeg").put("data", base64Whole)));
        parts.put(new JSONObject().put("inline_data", new JSONObject().put("mime_type", "image/jpeg").put("data", base64Split)));

        JSONObject payload = new JSONObject().put("contents", new JSONArray().put(new JSONObject().put("parts", parts)));
        try (OutputStream os = conn.getOutputStream()) {
            os.write(payload.toString().getBytes(StandardCharsets.UTF_8));
        }

        int code = conn.getResponseCode();
        InputStream stream = (code >= 200 && code < 300) ? conn.getInputStream() : conn.getErrorStream();
        BufferedReader br = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8));
        StringBuilder sb = new StringBuilder();
        String line;
        while ((line = br.readLine()) != null) sb.append(line);
        br.close();

        if (code < 200 || code >= 300) throw new GeminiHttpException(code, sb.toString());

        JSONObject root = new JSONObject(sb.toString());
        String rawText = root.getJSONArray("candidates").getJSONObject(0)
                .getJSONObject("content").getJSONArray("parts").getJSONObject(0).getString("text");
        return rawText.replace("```json", "").replace("```", "").trim();
    }

    private void runOfflineFallback(int moistureOpt, double terps, double weight, double diameter,
                                    boolean canHydrate, String reasonNote) {
        int offId = rgOfflineVisual.getCheckedRadioButtonId();
        if (offId == -1) {
            rgOfflineVisual.check(R.id.rbOffMed);
            offId = R.id.rbOffMed;
        }
        double gen = (offId == R.id.rbOffHigh) ? 8.5 : (offId == R.id.rbOffMed) ? 7.0 : 5.0;
        double post = (offId == R.id.rbOffHigh) ? 8.0 : (offId == R.id.rbOffMed) ? 6.8 : 5.0;
        try {
            JSONObject fallbackJson = new JSONObject()
                    .put("genetic_head_score", gen)
                    .put("post_harvest_score", post)
                    .put("structure_score", 7.8)
                    .put("head_analysis", reasonNote + " Visual trichome tier applied.");
            renderFormattedReport(processEngineMathAndBuildReport(fallbackJson.toString(), moistureOpt, terps, weight, diameter, canHydrate));
            saveBatchDraft();
        } catch (Exception e) {
            tvResults.setText("Offline error: " + e.getMessage());
        }
    }
    private String processEngineMathAndBuildReport(String jsonStr, int moistureOpt, double terps, double batchWeight,
                                                   double diameter, boolean canHydrate) throws Exception {
        JSONObject j = new JSONObject(jsonStr);
        double genetic = j.optDouble("genetic_head_score", 7.0);
        double postHarvest = j.optDouble("post_harvest_score", 7.0);
        double structure = j.optDouble("structure_score", 7.5);
        String headAnalysis = j.optString("head_analysis", "");
        double effMoist = (moistureOpt < 4 && canHydrate) ? 4.8 : moistureOpt;

        double score = ((genetic / 10.0) * 25.0) + ((postHarvest / 10.0) * 25.0) +
                       ((structure / 10.0) * 10.0) + ((effMoist / 5.0) * 25.0) + ((terps / 5.0) * 15.0);

        String startRhEst = moistureOpt == 1 ? "<50" : moistureOpt == 2 ? "52" : moistureOpt == 3 ? "56" : moistureOpt == 4 ? "59" : "62";
        double mult = batchWeight >= 20.0 ? 1.20 : 1.0;
        double activeHrs = (moistureOpt >= 5 || !canHydrate) ? 0.0 :
                Math.round(((5 - moistureOpt) * 1.45 * (batchWeight / 14.0) * mult) * 10.0) / 10.0;
        int charges = activeHrs <= 0 ? 0 : Math.max(1, (int) Math.ceil(activeHrs / 1.75));
        double eqHrs = activeHrs <= 0 ? 0.0 : (diameter <= 10.0 ? 16.5 : 24.0);

        boolean freshSticky = (terps >= 3.2 && moistureOpt >= 4);
        String recTemp = freshSticky ? "80" : "83";
        String recPsi = "800";
        String recTime = freshSticky ? "105-120s short cycle (30-45s hold after flow stops)" : "300s full cycle (30-45s hold after flow stops)";

        double subPressWt = Math.min(batchWeight, 6.0);
        double estPct = Math.max(6.0, Math.min(25.0, (score / 100.0) * 23.5 - (subPressWt <= 5.0 ? 0.75 : 0.0)));
        double estRosinG = subPressWt * (estPct / 100.0);
        double hybridHrs = Math.round((2.00 + (estRosinG * 0.45)) * 10.0) / 10.0;
        double fullDegasHrs = Math.round((4.25 + (estRosinG * 0.45)) * 10.0) / 10.0;

        etLogStartRh.setText(startRhEst);
        etLogActiveHydrateHrs.setText(String.format(Locale.US, "%.1f", activeHrs));
        etLogEqualizeHrs.setText(String.format(Locale.US, "%.1f", eqHrs));
        etLogMicron.setText("37");
        etLogPressTemp.setText(recTemp);
        etLogPressPsi.setText(recPsi);
        etLogPressTime.setText(recTime);
        etLogCureTier.setText("Option A Hybrid Badder (38°C)");
        etLogCureHours.setText(String.format(Locale.US, "%.1f", hybridHrs));

        String pressSummary = String.format(Locale.US,
                "Recommended (for ~%.1fg puck): 37u bag | %s°C | %s bag PSI (~1,600 gauge) | %s\n2nd Press: ~1,000 bag PSI (~2,000 gauge) SAME temp for gold; ~1,600 bag PSI + 91-102°C ONLY for dark rescue.",
                subPressWt, recTemp, recPsi, recTime);
        tvPressGuidance.setText(pressSummary);

        String cureSummary = String.format(Locale.US,
                "38°C Warm Cure (for ~%.2fg rosin):\n• Option A Hybrid Badder: %.1f hrs (50-65%% cloudy) -> 20-25m sealed cool -> whip.\n• Option B Full Degas Budder: %.1f hrs (100%% cream + top terp layer) -> 20-25m sealed cool -> slow fold (-0.5h if seeded).",
                estRosinG, hybridHrs, fullDegasHrs);
        tvCureGuidance.setText(cureSummary);

        return String.format(Locale.US,
                "1. READINESS SCORE: %.0f/100\n%s\n\n" +
                "2. HYDRATION PLAN (%.1fg BATCH)\n" +
                "Target 62%% RH via 68%% RH Hydrostone cutoff: ~%.1f active hrs (%d stone charges @ ~1.75h each; re-soak on 90m zero-movement stall, mid-run jar roll) + %.1fh Boveda 62%% equalization.\n\n" +
                "3. PRESS PARAMETERS & MICRON BAG\n%s\n\n" +
                "4. PROJECTED YIELD & QUALITY\n" +
                "~%.1f%% total (~%.2fg per %.1fg sub-batch; ~86%% 1st-press efficiency; de-stemming adds ~0.84%%).\n\n" +
                "5. OPTIONAL 38°C CURE DURATIONS\n%s",
                score, headAnalysis, batchWeight, activeHrs, charges, eqHrs, pressSummary, estPct, estRosinG, subPressWt, cureSummary);
    }

    private void renderFormattedReport(String text) {
        SpannableStringBuilder ssb = new SpannableStringBuilder(text);
        String[] headers = {
                "1. READINESS SCORE:",
                "2. HYDRATION PLAN",
                "3. PRESS PARAMETERS & MICRON BAG",
                "4. PROJECTED YIELD & QUALITY",
                "5. OPTIONAL 38°C CURE DURATIONS"
        };
        for (String h : headers) {
            int idx = text.indexOf(h);
            if (idx >= 0) {
                int end = text.indexOf("\n", idx);
                if (end < 0) end = text.length();
                ssb.setSpan(new ForegroundColorSpan(0xFF1565C0), idx, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                ssb.setSpan(new StyleSpan(Typeface.BOLD), idx, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
        }
        tvResults.setText(ssb);
    }
    private void logHydrationRun() {
        String entry = String.format(Locale.US,
                "- Hydration Log [Batch %.1fg]: StartRH=%s%%, ActiveHrs=%sh, BovedaEq=%sh",
                activeBatchTotalGrams, etLogStartRh.getText().toString(),
                etLogActiveHydrateHrs.getText().toString(), etLogEqualizeHrs.getText().toString());
        appendHistoryLine(entry);
        Toast.makeText(this, "Hydration run saved to AI memory!", Toast.LENGTH_SHORT).show();
    }

    private void savePressOutcome() {
        String vYield = etVirginYield.getText().toString().trim();
        if (vYield.isEmpty()) {
            Toast.makeText(this, "Enter at least 1st Press Yield (g)", Toast.LENGTH_SHORT).show();
            return;
        }
        double subWt = parseDoubleOrDefault(etPressSubWeight.getText().toString(), 6.0);
        pressedSoFarGrams += subWt;
        updateBatchTrackerLabel();

        String entry = String.format(Locale.US,
                "- Press Log [Batch %.1fg | Sub %.1fg]: %su bag, %sC, %s PSI, %s -> 1st: %sg, 2nd: %sg | %s",
                activeBatchTotalGrams, subWt, etLogMicron.getText().toString(),
                etLogPressTemp.getText().toString(), etLogPressPsi.getText().toString(),
                etLogPressTime.getText().toString(), vYield, etSecondYield.getText().toString(),
                etActualColor.getText().toString());
        appendHistoryLine(entry);

        suppressWeightAlert = true;
        etPressSubWeight.setText("");
        suppressWeightAlert = false;
        etVirginYield.setText("");
        etSecondYield.setText("");
        etActualColor.setText("");
        saveBatchDraft();
        Toast.makeText(this, "Press outcome saved! Batch tracker updated.", Toast.LENGTH_SHORT).show();
    }

    private void logCureRun() {
        String entry = String.format(Locale.US,
                "- Cure/Decarb Log: Method=%s, Hours=%sh, Result=%s",
                etLogCureTier.getText().toString(), etLogCureHours.getText().toString(),
                etLogCureResult.getText().toString());
        appendHistoryLine(entry);
        Toast.makeText(this, "Cure/Decarb log saved to AI memory!", Toast.LENGTH_SHORT).show();
    }

    private void appendHistoryLine(String entry) {
        String existing = prefs.getString("calibrated_batches", "");
        String[] lines = existing.split("\n");
        StringBuilder updated = new StringBuilder(entry);
        int count = 1;
        for (String line : lines) {
            if (!line.trim().isEmpty() && count < 60) {
                updated.append("\n").append(line);
                count++;
            }
        }
        prefs.edit().putString("calibrated_batches", updated.toString()).apply();
    }

    private void confirmDeleteLastEntry() {
        new AlertDialog.Builder(this)
                .setTitle("Delete Last Saved Entry?")
                .setMessage("Are you sure? This will permanently delete the most recent record from AI learning memory.")
                .setPositiveButton("Delete Permanently", (d, w) -> deleteLastHistoryLine())
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void deleteLastHistoryLine() {
        String existing = prefs.getString("calibrated_batches", "");
        int nl = existing.indexOf("\n");
        String updated = nl >= 0 ? existing.substring(nl + 1) : "";
        prefs.edit().putString("calibrated_batches", updated).apply();
        Toast.makeText(this, "Last entry permanently deleted.", Toast.LENGTH_SHORT).show();
    }

    private void deleteCurrentBatchFromHistory() {
        String tag = String.format(Locale.US, "[Batch %.1fg", activeBatchTotalGrams);
        String[] lines = prefs.getString("calibrated_batches", "").split("\n");
        StringBuilder kept = new StringBuilder();
        for (String l : lines) {
            if (!l.contains(tag) && !l.trim().isEmpty()) {
                if (kept.length() > 0) kept.append("\n");
                kept.append(l);
            }
        }
        prefs.edit().putString("calibrated_batches", kept.toString()).apply();
        pressedSoFarGrams = 0.0;
        activeBatchTotalGrams = 0.0;
        updateBatchTrackerLabel();
        Toast.makeText(this, "Entire batch deleted from AI memory.", Toast.LENGTH_SHORT).show();
    }

    private void confirmFactoryReset() {
        new AlertDialog.Builder(this)
                .setTitle("Factory Reset AI Training Data?")
                .setMessage("Warning: This will permanently delete all your logged training data and restore factory defaults. Would you like to go ahead?")
                .setPositiveButton("Yes, Reset Everything", (d, w) -> {
                    prefs.edit().remove("calibrated_batches").apply();
                    seedInitialHistory();
                    getSharedPreferences("RosinDraftPrefs", MODE_PRIVATE).edit().clear().apply();
                    pressedSoFarGrams = 0.0;
                    activeBatchTotalGrams = 0.0;
                    updateBatchTrackerLabel();
                    Toast.makeText(this, "Factory reset complete.", Toast.LENGTH_LONG).show();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }
    private void showFirstTimeSetupDialog() {
        String link1 = "https://" + "aistudio." + "google.com" + "/apikey";
        String link2 = "https://" + "console.cloud." + "google.com" + "/billing";
        String txt = "1. FIRST-TIME API KEY SETUP\n" +
                "Paste a free Gemini API key once on Tab 1 and tap Save (it auto-hides & locks safely).\nGet free key: " + link1 + "\n\n" +
                "2. OFF-PEAK TIMING VS. PENNIES-PER-SCAN PAID TIER\n" +
                "Free keys run fastest during off-peak hours (e.g., UK evenings). Busy daytime hours can trigger temporary 503 server spikes. For priority speed anytime at fractions of a penny per full-res scan, enable Pay-As-You-Go billing with a £2-£5 monthly budget cap: " + link2 + "\n\n" +
                "3. PHOTO TIPS (MACRO LENS + TORCH ON)\n" +
                "Switch your phone camera to Macro lens (close-up) with the torch ON for both Whole Flower and Inner Core shots so trichome heads are sharply lit.\n\n" +
                "4. 100% FREE OFFLINE MODE\n" +
                "No API key or internet? Select one of the 3 visual tiers on Tab 1 to run full calculations offline.";
        showGuideDialog("FIRST-TIME SETUP & PHOTO GUIDE", txt);
    }

    private String getFullSopGuideText() {
        return "1. HYGROMETER & 500ml JAR HYDRATION\n" +
                "• Salt Calibration: Damp table salt cap in sealed jar for 12-24h = exact 75% RH.\n" +
                "• Hydrostone Isolation & 90-Min Stall Rule: Isolate wet RAW Hydrostone on parchment/lid (never touch flower). 1 stone charge lasts ~1.5-2.0 hrs; re-soak if hygrometer shows 0% movement for 90 mins below 68% RH cutoff. Remove stone/hygrometer before mid-run jar roll.\n" +
                "• Boveda 62% Equalization: Swap at 68% RH; air scrubs at ~0.35% RH/min; seal 16-18 hrs for <=10mm buds until inner stem snaps cleanly.\n\n" +
                "2. PRESSING, 37u PURITY & 2ND PRESS\n" +
                "• Why 37u Micron Bags: Tighter mesh blocks chlorophyll, plant lipids, and waxes for pure rosin.\n" +
                "• Visual Flow Cutoff + 30-45s Hold: Once oil stops actively running out, hold 30-45s max (~1 min shorter ramp+hold on fresh/sticky flower).\n" +
                "• Golden 2nd Press: ~2,000 gauge PSI (~1,000 bag PSI) at SAME temp for clean gold; ~3,200 gauge PSI (~1,600 bag PSI) + 91-102°C ONLY for dark rescues.\n\n" +
                "3. TWO-TIER 38°C WARM CURE & OVERSHOOT WARNING\n" +
                "• Option A Hybrid Badder: Stop at 50-65% cloudy -> 20-25m sealed cool -> whip -> 12-24h rest.\n" +
                "• Option B Full Degas Budder: Stop at 100% pale-cream + separated top terpene layer & bubbles cleared -> 20-25m sealed cool -> one slow fold.\n" +
                "• Overshoot Warning: Always cool sealed 20-25 mins before opening. Exceeding time or >38°C evaporates terpenes into dry chalky crumble (note: THCA crystals melt at 70-85°C+, not 38°C).\n" +
                "• Visual Reference Stages: [Slot 1: Unfinished Sap] | [Slot 2: 50-65% Nucleated Ready-to-Whip] | [Slot 3: 100% Degassed] | [Slot 4: Finished Budder].";
    }
    private String getDiyFormulasText() {
        return "1. ACTUAL MATERIAL (PUCK) PSI\n" +
                "• Total Ram Force (lbs) = Gauge PSI x Ram Cylinder Area (pi x r^2)\n" +
                "• Material / Bag PSI = Total Ram Force / Pressed Puck Area (Circle: pi x r^2 | Flat: L x W)\n" +
                "• 7-Ton Example (1.5\" piston = 1.77 sq in; 2.1\" bottle-tech puck = 3.5 sq in): 1,600 gauge = ~800 bag PSI | 2,000 gauge = ~1,000 bag PSI | 3,200 gauge = ~1,600 bag PSI.\n\n" +
                "2. YIELD % FORMULAS\n" +
                "• Virgin % = (1st Press g / Raw Input g) x 100\n" +
                "• Total % = ((1st + 2nd g) / Raw Input g) x 100\n\n" +
                "3. HYDRATION SCALING & DIFFUSION\n" +
                "• Water Absorbed (g) = Flower g x Delta Moisture %\n" +
                "• Active Hours = Single-layer base (~2.5-3.0h per 14g dust-dry to 68% RH) x 1.15-1.25 multi-layer multiplier (28g+)\n" +
                "• Stone Charge Lifespan: ~1.5-2.0 hrs | Re-Soak Rule: 0% move for 90 mins\n" +
                "• Boveda Scrub: ~0.35% RH/min | Core Diffusion: ~16-18 hrs for <=10mm buds (<=5mm radius).\n\n" +
                "4. 38°C WARM CURE HOURS\n" +
                "• Hours = Base (2.00h Hybrid | 4.25h Full Degas) + (Rosin g x 0.45) - Seed Offset (0.50h if seeded).";
    }

    private String getLinksDirectoryText() {
        return "• Google AI Studio (Free Gemini API Key):\n" + "https://" + "aistudio." + "google.com" + "/apikey\n\n" +
               "• Google Cloud Billing & Budget Caps:\n" + "https://" + "console.cloud." + "google.com" + "/billing\n\n" +
               "• RAW Hydrostone Terracotta Humidifier:\n" + "https://" + "rawthentic." + "com" + "\n\n" +
               "• Boveda 62% RH Two-Way Humidity Packs:\n" + "https://" + "bovedainc." + "com" + "\n\n" +
               "• 37u Micron Rosin Filter Bags & Pin Moisture Meters:\n" + "https://" + "www." + "amazon.co.uk" + "/s?k=37+micron+rosin+bags+pin+moisture+meter";
    }

    private void showGuideDialog(String titleText, String bodyText) {
        Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xFFFFFFFF);
        root.setPadding(36, 36, 36, 36);

        TextView title = new TextView(this);
        title.setText(titleText);
        title.setTextColor(0xFF1565C0);
        title.setTextSize(17f);
        title.setTypeface(null, Typeface.BOLD);
        title.setPadding(0, 0, 0, 18);
        root.addView(title);

        ScrollView scroll = new ScrollView(this);
        scroll.setLayoutParams(new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1.0f));
        TextView body = new TextView(this);
        body.setText(bodyText);
        body.setTextColor(0xFF111111);
        body.setTextSize(14f);
        body.setLineSpacing(8f, 1.2f);
        Linkify.addLinks(body, Linkify.WEB_URLS);
        scroll.addView(body);
        root.addView(scroll);

        Button close = new Button(this);
        close.setText("CLOSE");
        close.setBackgroundColor(0xFF1565C0);
        close.setTextColor(0xFFFFFFFF);
        close.setOnClickListener(v -> dialog.dismiss());
        root.addView(close);

        dialog.setContentView(root);
        if (dialog.getWindow() != null) {
            dialog.getWindow().setLayout((int) (getResources().getDisplayMetrics().widthPixels * 0.94),
                    (int) (getResources().getDisplayMetrics().heightPixels * 0.86));
            dialog.getWindow().setBackgroundDrawable(new ColorDrawable(0xFFFFFFFF));
        }
        dialog.show();
    }

    private void setupTerpSlider() {
        sbTerps.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                double val = 1.0 + (progress / 10.0);
                String desc = val < 1.8 ? "Monoterpenes gone (hay)." :
                              val < 2.8 ? "Just detectable / weak aroma." :
                              val < 3.8 ? "Reasonable aroma." :
                              val < 4.6 ? "Strong, high-grade aroma." :
                              "Peak fresh terpene aroma — extremely loud, pungent resin profile.";
                tvTerpLabel.setText(String.format(Locale.US, "Terpene Intensity: %.1f - %s", val, desc));
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) {}
        });
    }

    private int getSelectedMoistureOption() {
        int id = rgMoisture.getCheckedRadioButtonId();
        if (id == R.id.rbDry1) return 1;
        if (id == R.id.rbDry2) return 2;
        if (id == R.id.rbDry3) return 3;
        if (id == R.id.rbDry4) return 4;
        return 5;
    }

    @Override
    protected void onPause() {
        super.onPause();
        saveBatchDraft();
    }

    private void saveBatchDraft() {
        getSharedPreferences("RosinDraftPrefs", MODE_PRIVATE).edit()
                .putString("weight", etWeight.getText().toString())
                .putString("diameter", etDiameter.getText().toString())
                .putInt("terps", sbTerps.getProgress())
                .putString("smell", etSmellProfile.getText().toString())
                .putFloat("batchTotal", (float) activeBatchTotalGrams)
                .putFloat("pressedSoFar", (float) pressedSoFarGrams)
                .apply();
    }

    private void restoreBatchDraft() {
        SharedPreferences d = getSharedPreferences("RosinDraftPrefs", MODE_PRIVATE);
        if (!d.contains("weight")) return;
        etWeight.setText(d.getString("weight", ""));
        etDiameter.setText(d.getString("diameter", ""));
        sbTerps.setProgress(d.getInt("terps", 20));
        etSmellProfile.setText(d.getString("smell", ""));
        activeBatchTotalGrams = d.getFloat("batchTotal", 0f);
        pressedSoFarGrams = d.getFloat("pressedSoFar", 0f);
        updateBatchTrackerLabel();
    }

    private boolean isNetworkAvailable() {
        ConnectivityManager cm = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
        NetworkInfo active = cm != null ? cm.getActiveNetworkInfo() : null;
        return active != null && active.isConnected();
    }

    private void openGallery() {
        Intent intent = new Intent(Intent.ACTION_PICK);
        intent.setType("image/*");
        imagePickerLauncher.launch(intent);
    }

    private Bitmap scaleBitmap(Bitmap bmp, int maxDim) {
        int w = bmp.getWidth(), h = bmp.getHeight();
        if (w <= maxDim && h <= maxDim) return bmp;
        float ratio = (float) w / h;
        return Bitmap.createScaledBitmap(bmp, w > h ? maxDim : Math.round(maxDim * ratio), h > w ? maxDim : Math.round(maxDim / ratio), true);
    }

    private String encodeToBase64(Bitmap bmp) {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        bmp.compress(Bitmap.CompressFormat.JPEG, 85, baos);
        return Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP);
    }

    private double parseDoubleOrDefault(String text, double fallback) {
        try { return Double.parseDouble(text.trim()); } catch (Exception e) { return fallback; }
    }
}
