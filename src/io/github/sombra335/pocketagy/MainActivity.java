package io.github.sombra335.pocketagy;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.DocumentsContract;
import android.provider.Settings;
import android.text.Editable;
import android.text.InputType;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.text.style.ForegroundColorSpan;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.webkit.CookieManager;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;

public class MainActivity extends Activity {

    private static final String ANTIGRAVITY_URL = "https://antigravity.google.com";
    private static final String PREFS_NAME = "pocket_agy_prefs";
    private static final String KEY_DEVICE_NAME = "device_name";
    private static final String KEY_STOP_ON_EXIT = "stop_on_exit";
    private static final String KEY_ADB_PORT = "adb_port";
    private static final int REQ_FILE_CHOOSER = 2001;
    private static final int REQ_NOTIF_PERM = 2002;

    private SharedPreferences prefs;
    private LinearLayout rootLayout;
    private LinearLayout workspaceView;
    private ScrollView onboardingView;
    private LinearLayout settingsView;
    private WebView webView;
    private ImageView brandMarkView;
    private TextView brandTitleText;
    private TextView devicePillBtn;
    private Button reloadHeaderBtn;
    private Button settingsHeaderBtn;
    private LinearLayout onboardingContainer;
    private LinearLayout settingsContent;

    // Onboarding widgets
    private ProgressBar setupProgress;
    private TextView setupStatusText;
    private Button installEngineBtn;
    private Button cliLoginBtn;
    private TextView loginStatusText;
    private LinearLayout authCodeRow;
    private EditText authCodeInput;
    private Button submitAuthBtn;
    private Button finishSetupBtn;

    // Settings widgets
    private TextView settingsAgentStatus;
    private Button settingsAgentToggleBtn;
    private EditText settingsNameInput;
    private Switch settingsStopSwitch;
    private TextView settingsAdbBadge;
    private TextView settingsNsdHint;
    private EditText settingsPairPort;
    private EditText settingsPairCode;
    private EditText settingsConnPort;
    private TextView settingsAdbOutput;

    // Overlay & Auto-Accept Settings widgets
    private TextView settingsOverlayBadge;
    private Button settingsGrantOverlayBtn;
    private Button modeAutoBtn, modeAlwaysBtn, modeOffBtn;
    private Button colorBlueBtn, colorGreenBtn, colorAmberBtn, colorPurpleBtn;
    private Button thickThinBtn, thickMedBtn, thickThickBtn;
    private Button spinAutoBtn, spinCwBtn, spinCcwBtn;
    private Switch settingsOverlayPillSwitch;
    private Switch settingsCaptureFlashSwitch;
    private TextView settingsStorageBadge;
    private Button settingsGrantStorageBtn;
    private boolean lastStorageGranted = false;
    private Button tabAgentBtn, tabOverlayBtn, tabAppsBtn, tabAdbBtn;
    private LinearLayout cardAgent, cardAdb, cardOverlay, cardApps, cardShared, cardPerms, cardMore;
    private LinearLayout manualPairingContainer;
    private int activeSettingsTab = 0;
    private Switch settingsRestrictAppsSwitch;
    private EditText settingsAppSearchInput;
    private TextView settingsAppCountBadge;
    private LinearLayout settingsAppListContainer;
    private java.util.List<AppEntry> installedAppsCache = new java.util.ArrayList<>();
    private final java.util.Set<String> allowedAppsSet = new java.util.HashSet<>();
    private Switch settingsAcceptEditsSwitch;
    private Switch settingsAutoArtifactsSwitch;
    private Switch settingsAllowOutsideSwitch;

    private static class AppEntry {
        final String label;
        final String packageName;
        AppEntry(String label, String packageName) {
            this.label = label;
            this.packageName = packageName;
        }
    }

    private AdbDiscoveryHelper adbDiscovery;
    private Process loginProcess;
    private BufferedWriter loginStdin;
    private ValueCallback<Uri[]> fileCallback;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private final BroadcastReceiver statusReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            boolean isRunning = intent.getBooleanExtra(DaemonService.EXTRA_RUNNING, false);
            updateDaemonUi(isRunning);
        }
    };

    private final BroadcastReceiver pairingReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            boolean ok = intent.getBooleanExtra(PairingNotificationHelper.EXTRA_SUCCESS, false);
            String msg = intent.getStringExtra(PairingNotificationHelper.EXTRA_MESSAGE);
            if (settingsAdbOutput != null) {
                settingsAdbOutput.setVisibility(View.VISIBLE);
                settingsAdbOutput.setTextColor(Color.parseColor(ok ? "#10B981" : "#F87171"));
                settingsAdbOutput.setText(msg != null ? msg : (ok ? "Paired!" : "Pairing failed"));
            }
            if (settingsView != null && settingsView.getVisibility() == View.VISIBLE) {
                checkAdbStatusAsync();
            }
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);

        if (!prefs.contains(KEY_DEVICE_NAME)) {
            prefs.edit().putString(KEY_DEVICE_NAME, EngineManager.getDefaultDeviceName(this)).apply();
        }

        requestNotificationPermissionIfNeeded();

        rootLayout = new LinearLayout(this);
        rootLayout.setOrientation(LinearLayout.VERTICAL);
        rootLayout.setBackgroundColor(Color.parseColor("#0B0B0D"));
        rootLayout.setFitsSystemWindows(true);

        buildWorkspaceView();
        buildOnboardingView();
        buildSettingsView();

        rootLayout.addView(workspaceView, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        rootLayout.addView(onboardingView, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        rootLayout.addView(settingsView, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        setContentView(rootLayout);
        applyResponsiveLayout();

        IntentFilter filter = new IntentFilter(DaemonService.ACTION_STATUS);
        IntentFilter pairFilter = new IntentFilter(PairingNotificationHelper.ACTION_PAIRING_RESULT);
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(statusReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
            registerReceiver(pairingReceiver, pairFilter, Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(statusReceiver, filter);
            registerReceiver(pairingReceiver, pairFilter);
        }

        refreshMode();
    }

    private void requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= 33) {
            if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIF_PERM);
            }
        }
    }

    private void refreshMode() {
        boolean ready = EngineManager.isEngineInstalled(this) && EngineManager.isLoggedIn(this);
        settingsView.setVisibility(View.GONE);
        stopAdbDiscovery();
        if (ready) {
            onboardingView.setVisibility(View.GONE);
            workspaceView.setVisibility(View.VISIBLE);
            updateDaemonUi(DaemonService.isRunning());
            startDaemonService();
            if (webView.getUrl() == null) {
                webView.loadUrl(ANTIGRAVITY_URL);
                handler.postDelayed(() -> {
                    if (webView != null && DaemonService.isRunning()) {
                        webView.reload();
                    }
                }, 2800);
            }
        } else {
            workspaceView.setVisibility(View.GONE);
            onboardingView.setVisibility(View.VISIBLE);
            refreshOnboardingState();
        }
    }

    private void buildWorkspaceView() {
        workspaceView = new LinearLayout(this);
        workspaceView.setOrientation(LinearLayout.VERTICAL);

        // Clean Google/Antigravity Header Bar
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setBackgroundColor(Color.parseColor("#111114"));
        bar.setPadding(dp(12), dp(6), dp(12), dp(6));
        bar.setGravity(Gravity.CENTER_VERTICAL);

        brandMarkView = new ImageView(this);
        brandMarkView.setImageResource(R.drawable.ic_brand_mark);
        brandMarkView.setScaleType(ImageView.ScaleType.FIT_CENTER);
        LinearLayout.LayoutParams markLp = new LinearLayout.LayoutParams(dp(16), dp(16));
        markLp.rightMargin = dp(7);
        bar.addView(brandMarkView, markLp);

        brandTitleText = new TextView(this);
        brandTitleText.setText("Pocket AGY");
        brandTitleText.setTextColor(Color.parseColor("#ECECEF"));
        brandTitleText.setTextSize(14.5f);
        brandTitleText.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        brandTitleText.setLetterSpacing(-0.01f);
        bar.addView(brandTitleText);

        devicePillBtn = new TextView(this);
        devicePillBtn.setTextSize(12f);
        devicePillBtn.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        devicePillBtn.setSingleLine(true);
        devicePillBtn.setEllipsize(TextUtils.TruncateAt.END);
        devicePillBtn.setGravity(Gravity.CENTER_VERTICAL);
        devicePillBtn.setMinHeight(dp(28));
        devicePillBtn.setBackground(pillDrawable("#1A1A1F", "#2A2A31", 14));
        devicePillBtn.setPadding(dp(10), dp(4), dp(10), dp(4));
        setDevicePillState("#FBBF24", getDeviceName());
        devicePillBtn.setOnClickListener(v -> {
            if (DaemonService.isRunning()) stopDaemonService();
            else startDaemonService();
        });
        LinearLayout.LayoutParams pillLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        pillLp.leftMargin = dp(12);
        bar.addView(devicePillBtn, pillLp);

        View spacer = new View(this);
        bar.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1f));

        reloadHeaderBtn = makeGhostIconBtn("↻");
        reloadHeaderBtn.setOnClickListener(v -> webView.reload());
        bar.addView(reloadHeaderBtn);

        settingsHeaderBtn = makeGhostIconBtn("⚙");
        settingsHeaderBtn.setOnClickListener(v -> openSettingsView());
        bar.addView(settingsHeaderBtn);

        workspaceView.addView(bar, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        View divider = new View(this);
        divider.setBackgroundColor(Color.parseColor("#232328"));
        workspaceView.addView(divider, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(1)));

        webView = new WebView(this);
        configureWebView(webView);
        workspaceView.addView(webView, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
    }

    private void buildOnboardingView() {
        onboardingView = new ScrollView(this);
        onboardingView.setFillViewport(true);
        onboardingView.setBackgroundColor(Color.parseColor("#0B0B0D"));

        onboardingContainer = new LinearLayout(this);
        onboardingContainer.setOrientation(LinearLayout.VERTICAL);
        onboardingContainer.setPadding(dp(16), dp(24), dp(16), dp(28));
        onboardingContainer.setGravity(Gravity.CENTER_HORIZONTAL);
        LinearLayout container = onboardingContainer;

        TextView title = new TextView(this);
        title.setText("Welcome to Pocket AGY");
        title.setTextColor(Color.parseColor("#ECECEF"));
        title.setTextSize(24f);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        title.setGravity(Gravity.CENTER);
        container.addView(title);

        TextView subtitle = new TextView(this);
        subtitle.setText("Unofficial local ARM64 host & workspace for " + getDeviceName());
        subtitle.setTextColor(Color.parseColor("#9CA3AF"));
        subtitle.setTextSize(14f);
        subtitle.setGravity(Gravity.CENTER);
        subtitle.setPadding(0, dp(6), 0, dp(20));
        container.addView(subtitle);

        // Card 1: Engine Installation
        LinearLayout card1 = makeCard();
        card1.addView(makeCardTitle("1. Local Agent Engine"));
        card1.addView(makeCardDesc("Installs a lightweight Ubuntu ARM64 environment, ADB, and Antigravity CLI inside the app. No Termux or PC required."));

        setupProgress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        setupProgress.setMax(100);
        setupProgress.setProgress(0);
        LinearLayout.LayoutParams pLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(8));
        pLp.topMargin = dp(12);
        card1.addView(setupProgress, pLp);

        setupStatusText = new TextView(this);
        setupStatusText.setText("Ready to install (~35 MB)");
        setupStatusText.setTextColor(Color.parseColor("#8AB4F8"));
        setupStatusText.setTextSize(12f);
        setupStatusText.setPadding(0, dp(6), 0, dp(10));
        card1.addView(setupStatusText);

        installEngineBtn = makePrimaryBtn("Install Engine");
        installEngineBtn.setOnClickListener(v -> runEngineInstall());
        card1.addView(installEngineBtn);
        container.addView(card1);

        // Card 2: Google Account Sign-In
        LinearLayout card2 = makeCard();
        card2.addView(makeCardTitle("2. Sign in with Google"));
        card2.addView(makeCardDesc("Opens Google Sign-In using your phone's browser so you can pick your existing Google account in one tap, then paste the code below."));

        cliLoginBtn = makePrimaryBtn("Sign in with Google");
        cliLoginBtn.setOnClickListener(v -> startCliLogin());
        card2.addView(cliLoginBtn);

        loginStatusText = new TextView(this);
        loginStatusText.setTextColor(Color.parseColor("#8AB4F8"));
        loginStatusText.setTextSize(12f);
        loginStatusText.setPadding(0, dp(8), 0, 0);
        loginStatusText.setVisibility(View.GONE);
        card2.addView(loginStatusText);

        authCodeRow = new LinearLayout(this);
        authCodeRow.setOrientation(LinearLayout.VERTICAL);
        authCodeRow.setVisibility(View.GONE);
        authCodeInput = makeInput("Paste authorization code or callback URL");
        authCodeRow.addView(authCodeInput);
        submitAuthBtn = makePrimaryBtn("Verify Login");
        submitAuthBtn.setOnClickListener(v -> submitAuthCode());
        authCodeRow.addView(submitAuthBtn);
        card2.addView(authCodeRow);
        container.addView(card2);

        // Card 3: Wireless ADB Tutorial (Optional)
        LinearLayout card3 = makeCard();
        card3.addView(makeCardTitle("3. Phone Control (Wireless ADB) — Optional"));
        card3.addView(makeCardDesc(
            "Let Antigravity run commands directly on your phone without a PC:\n" +
            "• Tap 'Open Developer Options' below.\n" +
            "• Enable 'Wireless debugging' and tap 'Pair device with pairing code'.\n" +
            "• Enter the pairing details in Settings anytime."
        ));
        Button devBtn = makeSecondaryBtn("Open Developer Options");
        devBtn.setOnClickListener(v -> openDeveloperOptions());
        card3.addView(devBtn);
        container.addView(card3);

        finishSetupBtn = makePrimaryBtn("Launch Workspace");
        finishSetupBtn.setOnClickListener(v -> refreshMode());
        LinearLayout.LayoutParams fLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(48));
        fLp.topMargin = dp(16);
        container.addView(finishSetupBtn, fLp);

        onboardingView.addView(container, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL));
    }

    private void buildSettingsView() {
        settingsView = new LinearLayout(this);
        settingsView.setOrientation(LinearLayout.VERTICAL);
        settingsView.setBackgroundColor(Color.parseColor("#0B0B0D"));
        settingsView.setVisibility(View.GONE);

        // Top Bar with Back button
        LinearLayout topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setBackgroundColor(Color.parseColor("#111114"));
        topBar.setPadding(dp(14), dp(10), dp(14), dp(10));
        topBar.setGravity(Gravity.CENTER_VERTICAL);

        Button backBtn = makeHeaderBtn("← Back");
        LinearLayout.LayoutParams backLp = (LinearLayout.LayoutParams) backBtn.getLayoutParams();
        backLp.leftMargin = 0;
        backBtn.setOnClickListener(v -> closeSettingsView());
        topBar.addView(backBtn);

        TextView title = new TextView(this);
        title.setText("Settings");
        title.setTextColor(Color.parseColor("#ECECEF"));
        title.setTextSize(17f);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tLp.leftMargin = dp(14);
        topBar.addView(title, tLp);

        settingsView.addView(topBar, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        View divider = new View(this);
        divider.setBackgroundColor(Color.parseColor("#232328"));
        settingsView.addView(divider, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(1)));

        // Clean 4-tab switcher for Settings
        LinearLayout tabBar = new LinearLayout(this);
        tabBar.setOrientation(LinearLayout.HORIZONTAL);
        tabBar.setBackgroundColor(Color.parseColor("#111114"));
        tabBar.setPadding(dp(14), dp(8), dp(14), dp(10));
        tabAgentBtn = makeChipBtn("Agent", v -> selectSettingsTab(0));
        tabOverlayBtn = makeChipBtn("Overlay", v -> selectSettingsTab(1));
        tabAppsBtn = makeChipBtn("Apps", v -> selectSettingsTab(2));
        tabAdbBtn = makeChipBtn("ADB & Files", v -> selectSettingsTab(3));
        tabBar.addView(tabAgentBtn, chipLp(true));
        tabBar.addView(tabOverlayBtn, chipLp(true));
        tabBar.addView(tabAppsBtn, chipLp(true));
        tabBar.addView(tabAdbBtn, chipLp(false));
        settingsView.addView(tabBar, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        settingsContent = new LinearLayout(this);
        settingsContent.setOrientation(LinearLayout.VERTICAL);
        settingsContent.setPadding(dp(16), dp(16), dp(16), dp(28));
        LinearLayout content = settingsContent;

        // Card 1: Device & Agent
        cardAgent = makeCard();
        cardAgent.addView(makeCardTitle("Device & Agent"));

        LinearLayout statusRow = new LinearLayout(this);
        statusRow.setOrientation(LinearLayout.HORIZONTAL);
        statusRow.setGravity(Gravity.CENTER_VERTICAL);
        statusRow.setPadding(0, dp(4), 0, dp(10));
        settingsAgentStatus = new TextView(this);
        settingsAgentStatus.setTextSize(13f);
        settingsAgentStatus.setTypeface(null, Typeface.BOLD);
        statusRow.addView(settingsAgentStatus, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        settingsAgentToggleBtn = makeHeaderBtn("Stop");
        settingsAgentToggleBtn.setOnClickListener(v -> {
            if (DaemonService.isRunning()) stopDaemonService();
            else startDaemonService();
            handler.postDelayed(this::refreshSettingsStatus, 400);
        });
        statusRow.addView(settingsAgentToggleBtn);
        cardAgent.addView(statusRow);

        cardAgent.addView(makeFieldLabel("Device Name (shown in Antigravity workspace)"));
        settingsNameInput = makeInput("Device Name");
        cardAgent.addView(settingsNameInput);

        settingsStopSwitch = new Switch(this);
        settingsStopSwitch.setText("Stop agent when closing app (PC mode)");
        settingsStopSwitch.setTextColor(Color.parseColor("#D4D4D8"));
        settingsStopSwitch.setTextSize(13f);
        settingsStopSwitch.setPadding(0, dp(14), 0, dp(10));
        cardAgent.addView(settingsStopSwitch);

        Button saveDeviceBtn = makePrimaryBtn("Save & Restart Agent");
        saveDeviceBtn.setOnClickListener(v -> {
            String newName = settingsNameInput.getText().toString().trim();
            if (newName.isEmpty()) newName = EngineManager.getDefaultDeviceName(this);
            prefs.edit()
                .putString(KEY_DEVICE_NAME, newName)
                .putBoolean(KEY_STOP_ON_EXIT, settingsStopSwitch.isChecked())
                .putString(KEY_ADB_PORT, settingsConnPort.getText().toString().trim())
                .apply();
            updateDaemonUi(DaemonService.isRunning());
            stopDaemonService();
            handler.postDelayed(() -> {
                startDaemonService();
                refreshSettingsStatus();
            }, 600);
            Toast.makeText(this, "Saved! Restarting as " + newName, Toast.LENGTH_SHORT).show();
        });
        cardAgent.addView(saveDeviceBtn);
        content.addView(cardAgent);

        // Card 2: Phone Control (Wireless ADB)
        cardAdb = makeCard();
        LinearLayout adbHeaderRow = new LinearLayout(this);
        adbHeaderRow.setOrientation(LinearLayout.HORIZONTAL);
        adbHeaderRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView adbTitle = makeCardTitle("Phone Control (Wireless ADB)");
        adbHeaderRow.addView(adbTitle, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Button reconnectBtn = makeHeaderBtn("Reconnect");
        reconnectBtn.setOnClickListener(v -> runAdbPairOrConnect(true));
        adbHeaderRow.addView(reconnectBtn);
        cardAdb.addView(adbHeaderRow);

        settingsAdbBadge = new TextView(this);
        settingsAdbBadge.setText("Checking self-ADB...");
        settingsAdbBadge.setTextColor(Color.parseColor("#9CA3AF"));
        settingsAdbBadge.setTextSize(12f);
        settingsAdbBadge.setPadding(0, dp(2), 0, dp(8));
        cardAdb.addView(settingsAdbBadge);

        cardAdb.addView(makeCardDesc(
            "1. Tap 'Start Wireless Pairing' below, turn on Wireless debugging, and tap 'Pair device with pairing code'.\n" +
            "2. Pull down your notifications, type the 6-digit code, and tap Send."
        ));

        Button openDevBtn = makePrimaryBtn("Start Wireless Pairing");
        openDevBtn.setOnClickListener(v -> openDeveloperOptions());
        cardAdb.addView(openDevBtn);

        Button mobileAdbBtn = makeSecondaryBtn("Enable Mobile-Data Control (No Wi-Fi needed)");
        mobileAdbBtn.setOnClickListener(v -> runMobileDataAdbSetup());
        cardAdb.addView(mobileAdbBtn);

        settingsNsdHint = new TextView(this);
        settingsNsdHint.setText("Listening for Wireless Debugging ports...");
        settingsNsdHint.setTextColor(Color.parseColor("#A78BFA"));
        settingsNsdHint.setTextSize(12f);
        settingsNsdHint.setPadding(0, dp(10), 0, dp(2));
        cardAdb.addView(settingsNsdHint);

        Button toggleManualBtn = makeSecondaryBtn("Manual Pairing (Advanced) ▾");
        cardAdb.addView(toggleManualBtn);

        manualPairingContainer = new LinearLayout(this);
        manualPairingContainer.setOrientation(LinearLayout.VERTICAL);
        manualPairingContainer.setVisibility(View.GONE);

        manualPairingContainer.addView(makeFieldLabel("Pairing Port (leave blank if already paired)"));
        settingsPairPort = makeInput("e.g. 39231");
        settingsPairPort.setInputType(InputType.TYPE_CLASS_NUMBER);
        manualPairingContainer.addView(settingsPairPort);

        manualPairingContainer.addView(makeFieldLabel("6-Digit Pairing Code"));
        settingsPairCode = makeInput("e.g. 940381");
        settingsPairCode.setInputType(InputType.TYPE_CLASS_NUMBER);
        manualPairingContainer.addView(settingsPairCode);

        manualPairingContainer.addView(makeFieldLabel("Connection Port (5555 if tcpip enabled, or Wireless port)"));
        settingsConnPort = makeInput("e.g. 5555");
        settingsConnPort.setInputType(InputType.TYPE_CLASS_NUMBER);
        manualPairingContainer.addView(settingsConnPort);

        Button pairConnectBtn = makePrimaryBtn("Pair & Connect Manually");
        pairConnectBtn.setOnClickListener(v -> runAdbPairOrConnect(false));
        manualPairingContainer.addView(pairConnectBtn);
        cardAdb.addView(manualPairingContainer);

        toggleManualBtn.setOnClickListener(v -> {
            boolean show = manualPairingContainer.getVisibility() != View.VISIBLE;
            manualPairingContainer.setVisibility(show ? View.VISIBLE : View.GONE);
            toggleManualBtn.setText(show ? "Manual Pairing (Advanced) ▴" : "Manual Pairing (Advanced) ▾");
        });

        settingsAdbOutput = new TextView(this);
        settingsAdbOutput.setTextColor(Color.parseColor("#9CA3AF"));
        settingsAdbOutput.setTextSize(12f);
        settingsAdbOutput.setBackground(pillDrawable("#111114", "#232328", 10));
        settingsAdbOutput.setPadding(dp(12), dp(10), dp(12), dp(10));
        settingsAdbOutput.setVisibility(View.GONE);
        LinearLayout.LayoutParams outLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        outLp.topMargin = dp(10);
        cardAdb.addView(settingsAdbOutput, outLp);

        content.addView(cardAdb);

        // Card 3: Screen Control Frame (Overlay)
        cardOverlay = makeCard();
        cardOverlay.addView(makeCardTitle("Screen Control Frame (Overlay)"));

        settingsOverlayBadge = new TextView(this);
        settingsOverlayBadge.setTextSize(12f);
        settingsOverlayBadge.setPadding(0, dp(2), 0, dp(6));
        cardOverlay.addView(settingsOverlayBadge);

        cardOverlay.addView(makeCardDesc(
            "Displays spinning alternating color segments on the active screen (Phone or Samsung DeX) + a draggable Stop pill: blue while acting, amber while thinking, and pure white flash on screenshots."
        ));

        settingsGrantOverlayBtn = makeSecondaryBtn("Grant Overlay Permission");
        settingsGrantOverlayBtn.setOnClickListener(v -> openOverlayPermissionSettings());
        cardOverlay.addView(settingsGrantOverlayBtn);

        cardOverlay.addView(makeFieldLabel("Frame Mode"));
        LinearLayout modeRow = makeChipRow();
        modeAutoBtn = makeChipBtn("Auto on Control", v -> setOverlayMode("auto"));
        modeAlwaysBtn = makeChipBtn("Always On", v -> setOverlayMode("always"));
        modeOffBtn = makeChipBtn("Off", v -> setOverlayMode("off"));
        modeRow.addView(modeAutoBtn, chipLp(true));
        modeRow.addView(modeAlwaysBtn, chipLp(true));
        modeRow.addView(modeOffBtn, chipLp(false));
        cardOverlay.addView(modeRow);

        cardOverlay.addView(makeFieldLabel("Border Color"));
        LinearLayout colorRow = makeChipRow();
        colorBlueBtn = makeChipBtn("Blue", v -> setOverlayColor("#8AB4F8"));
        colorGreenBtn = makeChipBtn("Emerald", v -> setOverlayColor("#34D399"));
        colorAmberBtn = makeChipBtn("Amber", v -> setOverlayColor("#FBBF24"));
        colorPurpleBtn = makeChipBtn("Purple", v -> setOverlayColor("#A78BFA"));
        colorRow.addView(colorBlueBtn, chipLp(true));
        colorRow.addView(colorGreenBtn, chipLp(true));
        colorRow.addView(colorAmberBtn, chipLp(true));
        colorRow.addView(colorPurpleBtn, chipLp(false));
        cardOverlay.addView(colorRow);

        cardOverlay.addView(makeFieldLabel("Border Thickness"));
        LinearLayout thickRow = makeChipRow();
        thickThinBtn = makeChipBtn("Thin", v -> setOverlayThickness(3));
        thickMedBtn = makeChipBtn("Medium", v -> setOverlayThickness(5));
        thickThickBtn = makeChipBtn("Thick", v -> setOverlayThickness(8));
        thickRow.addView(thickThinBtn, chipLp(true));
        thickRow.addView(thickMedBtn, chipLp(true));
        thickRow.addView(thickThickBtn, chipLp(false));
        cardOverlay.addView(thickRow);

        cardOverlay.addView(makeFieldLabel("Spin Direction"));
        LinearLayout spinRow = makeChipRow();
        spinAutoBtn = makeChipBtn("Auto (CW/CCW)", v -> setOverlaySpin("auto"));
        spinCwBtn = makeChipBtn("Clockwise", v -> setOverlaySpin("cw"));
        spinCcwBtn = makeChipBtn("Anticlockwise", v -> setOverlaySpin("ccw"));
        spinRow.addView(spinAutoBtn, chipLp(true));
        spinRow.addView(spinCwBtn, chipLp(true));
        spinRow.addView(spinCcwBtn, chipLp(false));
        cardOverlay.addView(spinRow);

        settingsOverlayPillSwitch = new Switch(this);
        settingsOverlayPillSwitch.setText("Show floating status & Stop pill");
        settingsOverlayPillSwitch.setTextColor(Color.parseColor("#D4D4D8"));
        settingsOverlayPillSwitch.setTextSize(13f);
        settingsOverlayPillSwitch.setPadding(0, dp(12), 0, dp(8));
        settingsOverlayPillSwitch.setOnCheckedChangeListener((btn, checked) -> {
            prefs.edit().putBoolean(DaemonService.KEY_OVERLAY_PILL, checked).apply();
            sendOverlayAction(DaemonService.ACTION_REFRESH_OVERLAY);
        });
        cardOverlay.addView(settingsOverlayPillSwitch);

        settingsCaptureFlashSwitch = new Switch(this);
        settingsCaptureFlashSwitch.setText("Flash white frame when taking screenshots");
        settingsCaptureFlashSwitch.setTextColor(Color.parseColor("#D4D4D8"));
        settingsCaptureFlashSwitch.setTextSize(13f);
        settingsCaptureFlashSwitch.setPadding(0, dp(4), 0, dp(10));
        settingsCaptureFlashSwitch.setOnCheckedChangeListener((btn, checked) ->
            prefs.edit().putBoolean(DaemonService.KEY_OVERLAY_CAPTURE_FLASH, checked).apply());
        cardOverlay.addView(settingsCaptureFlashSwitch);

        LinearLayout previewRow = makeChipRow();
        Button previewOverlayBtn = makeChipBtn("Preview Frame (5s)", v -> {
            if (!Settings.canDrawOverlays(this)) {
                Toast.makeText(this, "Grant overlay permission first.", Toast.LENGTH_SHORT).show();
                openOverlayPermissionSettings();
                return;
            }
            sendOverlayAction(DaemonService.ACTION_TEST_OVERLAY);
            Toast.makeText(this, "Showing control frame on active displays...", Toast.LENGTH_SHORT).show();
        });
        Button previewCaptureBtn = makeChipBtn("Test Screenshot Frame", v -> {
            if (!Settings.canDrawOverlays(this)) {
                Toast.makeText(this, "Grant overlay permission first.", Toast.LENGTH_SHORT).show();
                openOverlayPermissionSettings();
                return;
            }
            sendOverlayAction(DaemonService.ACTION_TEST_CAPTURE);
        });
        previewRow.addView(previewOverlayBtn, chipLp(true));
        previewRow.addView(previewCaptureBtn, chipLp(false));
        cardOverlay.addView(previewRow);
        content.addView(cardOverlay);

        // Card 3B: App Access Control
        cardApps = makeCard();
        cardApps.addView(makeCardTitle("App Access Control"));
        cardApps.addView(makeCardDesc(
            "Choose which installed apps Pocket AGY is allowed to launch or automate via self-ADB."
        ));

        settingsAppCountBadge = new TextView(this);
        settingsAppCountBadge.setTextSize(13f);
        settingsAppCountBadge.setPadding(0, 0, 0, dp(8));
        cardApps.addView(settingsAppCountBadge);

        settingsRestrictAppsSwitch = new Switch(this);
        settingsRestrictAppsSwitch.setText("Restrict agent to selected apps only");
        settingsRestrictAppsSwitch.setTextColor(Color.parseColor("#D4D4D8"));
        settingsRestrictAppsSwitch.setTextSize(13f);
        settingsRestrictAppsSwitch.setPadding(0, dp(4), 0, dp(10));
        settingsRestrictAppsSwitch.setOnCheckedChangeListener((btn, checked) -> {
            prefs.edit().putBoolean("restrict_apps", checked).apply();
            EngineManager.syncAllowedApps(this);
            refreshAppAccessBadge();
        });
        cardApps.addView(settingsRestrictAppsSwitch);

        LinearLayout appActionRow = makeChipRow();
        Button allowAllAppsBtn = makeChipBtn("Select All", v -> setAllAppsAllowed(true));
        Button clearAppsBtn = makeChipBtn("Clear All", v -> setAllAppsAllowed(false));
        appActionRow.addView(allowAllAppsBtn, chipLp(true));
        appActionRow.addView(clearAppsBtn, chipLp(false));
        cardApps.addView(appActionRow);

        settingsAppSearchInput = makeInput("Filter installed apps...");
        settingsAppSearchInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                renderFilteredAppsList(s != null ? s.toString() : "");
            }
            @Override public void afterTextChanged(Editable s) {}
        });
        cardApps.addView(settingsAppSearchInput);

        settingsAppListContainer = new LinearLayout(this);
        settingsAppListContainer.setOrientation(LinearLayout.VERTICAL);
        settingsAppListContainer.setPadding(0, dp(10), 0, 0);
        cardApps.addView(settingsAppListContainer);

        content.addView(cardApps);

        // Card 3b: Common Shared Storage Folder
        cardShared = makeCard();
        cardShared.addView(makeCardTitle("Shared Phone Folder"));
        settingsStorageBadge = new TextView(this);
        settingsStorageBadge.setTextSize(12f);
        settingsStorageBadge.setPadding(0, dp(2), 0, dp(6));
        cardShared.addView(settingsStorageBadge);
        cardShared.addView(makeCardDesc(
            "Common folder at /sdcard/PocketAGY (mapped to /root/shared inside proot) so both you and Pocket AGY can easily save and open files."
        ));
        LinearLayout sharedBtnRow = makeChipRow();
        settingsGrantStorageBtn = makeChipBtn("Grant Storage Access", v -> requestStorageAccess());
        Button openSharedBtn = makeChipBtn("Open Shared Folder", v -> openSharedFolder());
        sharedBtnRow.addView(settingsGrantStorageBtn, chipLp(true));
        sharedBtnRow.addView(openSharedBtn, chipLp(false));
        cardShared.addView(sharedBtnRow);
        content.addView(cardShared);

        // Card 4: Auto-Accept & Agent Permissions
        cardPerms = makeCard();
        cardPerms.addView(makeCardTitle("Permissions & Auto-Accept"));
        cardPerms.addView(makeCardDesc(
            "Choose whether Pocket AGY runs actions automatically or asks you first."
        ));

        LinearLayout presetRow = makeChipRow();
        Button handsFreeBtn = makeChipBtn("Hands-Free (Auto)", v -> applyPermissionPreset(true));
        Button safePresetBtn = makeChipBtn("Safe (Ask First)", v -> applyPermissionPreset(false));
        presetRow.addView(handsFreeBtn, chipLp(true));
        presetRow.addView(safePresetBtn, chipLp(false));
        cardPerms.addView(presetRow);

        settingsAcceptEditsSwitch = new Switch(this);
        settingsAcceptEditsSwitch.setText("Auto-accept file edits");
        settingsAcceptEditsSwitch.setTextColor(Color.parseColor("#D4D4D8"));
        settingsAcceptEditsSwitch.setTextSize(13f);
        settingsAcceptEditsSwitch.setPadding(0, dp(12), 0, dp(6));
        cardPerms.addView(settingsAcceptEditsSwitch);

        settingsAutoArtifactsSwitch = new Switch(this);
        settingsAutoArtifactsSwitch.setText("Auto-proceed plans & artifacts");
        settingsAutoArtifactsSwitch.setTextColor(Color.parseColor("#D4D4D8"));
        settingsAutoArtifactsSwitch.setTextSize(13f);
        settingsAutoArtifactsSwitch.setPadding(0, dp(6), 0, dp(6));
        cardPerms.addView(settingsAutoArtifactsSwitch);

        settingsAllowOutsideSwitch = new Switch(this);
        settingsAllowOutsideSwitch.setText("Allow file access outside workspace");
        settingsAllowOutsideSwitch.setTextColor(Color.parseColor("#D4D4D8"));
        settingsAllowOutsideSwitch.setTextSize(13f);
        settingsAllowOutsideSwitch.setPadding(0, dp(6), 0, dp(10));
        cardPerms.addView(settingsAllowOutsideSwitch);

        Button applyPermsBtn = makePrimaryBtn("Save & Sync Agent");
        applyPermsBtn.setOnClickListener(v -> applyCliSettingsNow());
        cardPerms.addView(applyPermsBtn);
        content.addView(cardPerms);

        // Card 5: Help & Account
        cardMore = makeCard();
        cardMore.addView(makeCardTitle("Help & Account"));

        Button logsBtn = makeSecondaryBtn("View Agent Logs");
        logsBtn.setOnClickListener(v -> showLogsDialog());
        cardMore.addView(logsBtn);

        Button setupBtn = makeSecondaryBtn("Setup Wizard (Switch Account / Reinstall)");
        setupBtn.setOnClickListener(v -> {
            closeSettingsView();
            workspaceView.setVisibility(View.GONE);
            onboardingView.setVisibility(View.VISIBLE);
            refreshOnboardingState();
        });
        cardMore.addView(setupBtn);

        content.addView(cardMore);
        scroll.addView(content, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL));
        settingsView.addView(scroll, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
    }

    private void openSettingsView() {
        settingsNameInput.setText(getDeviceName());
        settingsStopSwitch.setChecked(prefs.getBoolean(KEY_STOP_ON_EXIT, true));
        String savedPort = prefs.getString(KEY_ADB_PORT, "5555").replaceAll("[^0-9]", "");
        if (savedPort.isEmpty() || savedPort.length() > 5) {
            savedPort = "5555";
            prefs.edit().putString(KEY_ADB_PORT, "5555").apply();
        }
        settingsConnPort.setText(savedPort);
        refreshSettingsStatus();
        refreshOverlayAndCliUi();
        loadAllowedAppsState();
        selectSettingsTab(activeSettingsTab);
        checkAdbStatusAsync();
        startAdbDiscovery();

        workspaceView.setVisibility(View.GONE);
        settingsView.setVisibility(View.VISIBLE);
    }

    @Override
    protected void onResume() {
        super.onResume();
        boolean nowStorage = hasAllFilesAccess();
        if (nowStorage && !lastStorageGranted && DaemonService.isRunning()) {
            stopDaemonService();
            handler.postDelayed(this::startDaemonService, 600);
            Toast.makeText(this, "Storage granted! Restarting agent to mount /root/shared…", Toast.LENGTH_SHORT).show();
        }
        lastStorageGranted = nowStorage;
        if (settingsView != null && settingsView.getVisibility() == View.VISIBLE) {
            refreshOverlayAndCliUi();
        }
    }

    private void selectSettingsTab(int tabIndex) {
        activeSettingsTab = tabIndex;
        styleChip(tabAgentBtn, tabIndex == 0);
        styleChip(tabOverlayBtn, tabIndex == 1);
        styleChip(tabAppsBtn, tabIndex == 2);
        styleChip(tabAdbBtn, tabIndex == 3);
        if (cardAgent != null) cardAgent.setVisibility(tabIndex == 0 ? View.VISIBLE : View.GONE);
        if (cardPerms != null) cardPerms.setVisibility(tabIndex == 0 ? View.VISIBLE : View.GONE);
        if (cardMore != null) cardMore.setVisibility(tabIndex == 0 ? View.VISIBLE : View.GONE);
        if (cardOverlay != null) cardOverlay.setVisibility(tabIndex == 1 ? View.VISIBLE : View.GONE);
        if (cardApps != null) {
            cardApps.setVisibility(tabIndex == 2 ? View.VISIBLE : View.GONE);
            if (tabIndex == 2 && installedAppsCache.isEmpty()) {
                loadInstalledAppsAsync();
            }
        }
        if (cardAdb != null) cardAdb.setVisibility(tabIndex == 3 ? View.VISIBLE : View.GONE);
        if (cardShared != null) cardShared.setVisibility(tabIndex == 3 ? View.VISIBLE : View.GONE);
    }

    private void loadAllowedAppsState() {
        allowedAppsSet.clear();
        java.util.Set<String> saved = prefs.getStringSet("allowed_apps", null);
        if (saved != null) allowedAppsSet.addAll(saved);
        if (settingsRestrictAppsSwitch != null) {
            settingsRestrictAppsSwitch.setChecked(prefs.getBoolean("restrict_apps", false));
        }
        refreshAppAccessBadge();
    }

    private void refreshAppAccessBadge() {
        if (settingsAppCountBadge == null) return;
        boolean restrict = prefs.getBoolean("restrict_apps", false);
        if (!restrict) {
            settingsAppCountBadge.setText("Access mode: ● All installed apps allowed");
            settingsAppCountBadge.setTextColor(Color.parseColor("#10B981"));
        } else {
            settingsAppCountBadge.setText("Access mode: ● Allowlist (" + allowedAppsSet.size() + " apps selected)");
            settingsAppCountBadge.setTextColor(Color.parseColor("#A78BFA"));
        }
    }

    private void setAllAppsAllowed(boolean allow) {
        allowedAppsSet.clear();
        if (allow) {
            for (AppEntry app : installedAppsCache) {
                allowedAppsSet.add(app.packageName);
            }
        }
        prefs.edit().putStringSet("allowed_apps", new java.util.HashSet<>(allowedAppsSet)).apply();
        EngineManager.syncAllowedApps(this);
        refreshAppAccessBadge();
        String q = settingsAppSearchInput != null ? settingsAppSearchInput.getText().toString() : "";
        renderFilteredAppsList(q);
    }

    private void loadInstalledAppsAsync() {
        if (settingsAppListContainer == null) return;
        settingsAppListContainer.removeAllViews();
        TextView loading = new TextView(this);
        loading.setText("Loading installed apps...");
        loading.setTextColor(Color.parseColor("#9CA3AF"));
        loading.setTextSize(12f);
        settingsAppListContainer.addView(loading);

        new Thread(() -> {
            PackageManager pm = getPackageManager();
            Intent mainIntent = new Intent(Intent.ACTION_MAIN, null);
            mainIntent.addCategory(Intent.CATEGORY_LAUNCHER);
            java.util.List<ResolveInfo> resolved = pm.queryIntentActivities(mainIntent, 0);
            java.util.Map<String, AppEntry> dedup = new java.util.HashMap<>();
            for (ResolveInfo ri : resolved) {
                if (ri.activityInfo == null) continue;
                String pkg = ri.activityInfo.packageName;
                if (pkg == null || pkg.equals(getPackageName()) || dedup.containsKey(pkg)) continue;
                CharSequence cs = ri.loadLabel(pm);
                String label = cs != null ? cs.toString() : pkg;
                dedup.put(pkg, new AppEntry(label, pkg));
            }
            java.util.List<AppEntry> sorted = new java.util.ArrayList<>(dedup.values());
            sorted.sort((a, b) -> a.label.compareToIgnoreCase(b.label));
            handler.post(() -> {
                installedAppsCache = sorted;
                String q = settingsAppSearchInput != null ? settingsAppSearchInput.getText().toString() : "";
                renderFilteredAppsList(q);
            });
        }).start();
    }

    private void renderFilteredAppsList(String query) {
        if (settingsAppListContainer == null) return;
        settingsAppListContainer.removeAllViews();
        String q = query != null ? query.trim().toLowerCase(java.util.Locale.US) : "";
        int shown = 0;
        for (final AppEntry app : installedAppsCache) {
            if (!q.isEmpty()
                && !app.label.toLowerCase(java.util.Locale.US).contains(q)
                && !app.packageName.toLowerCase(java.util.Locale.US).contains(q)) {
                continue;
            }
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(12), dp(10), dp(12), dp(10));
            row.setBackground(pillDrawable("#111114", "#232328", 10));
            LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rLp.bottomMargin = dp(8);

            LinearLayout textCol = new LinearLayout(this);
            textCol.setOrientation(LinearLayout.VERTICAL);
            TextView nameTv = new TextView(this);
            nameTv.setText(app.label);
            nameTv.setTextColor(Color.parseColor("#ECECEF"));
            nameTv.setTextSize(13f);
            nameTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            TextView pkgTv = new TextView(this);
            pkgTv.setText(app.packageName);
            pkgTv.setTextColor(Color.parseColor("#71717A"));
            pkgTv.setTextSize(11f);
            textCol.addView(nameTv);
            textCol.addView(pkgTv);
            row.addView(textCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            Switch sw = new Switch(this);
            sw.setChecked(allowedAppsSet.contains(app.packageName));
            sw.setOnCheckedChangeListener((b, checked) -> {
                if (checked) allowedAppsSet.add(app.packageName);
                else allowedAppsSet.remove(app.packageName);
                prefs.edit().putStringSet("allowed_apps", new java.util.HashSet<>(allowedAppsSet)).apply();
                EngineManager.syncAllowedApps(this);
                refreshAppAccessBadge();
            });
            row.addView(sw);
            settingsAppListContainer.addView(row, rLp);
            shown++;
        }
        if (shown == 0) {
            TextView empty = new TextView(this);
            empty.setText("No matching launchable apps found.");
            empty.setTextColor(Color.parseColor("#71717A"));
            empty.setTextSize(12f);
            settingsAppListContainer.addView(empty);
        }
    }

    private void setOverlaySpin(String dir) {
        prefs.edit().putString(DaemonService.KEY_OVERLAY_SPIN, dir).apply();
        refreshOverlayAndCliUi();
        sendOverlayAction(DaemonService.ACTION_REFRESH_OVERLAY);
    }

    private void openOverlayPermissionSettings() {
        try {
            Intent i = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:" + getPackageName()));
            startActivity(i);
        } catch (Exception e) {
            startActivity(new Intent(Settings.ACTION_SETTINGS));
        }
    }

    private void setOverlayMode(String mode) {
        prefs.edit().putString(DaemonService.KEY_OVERLAY_MODE, mode).apply();
        refreshOverlayAndCliUi();
        sendOverlayAction(DaemonService.ACTION_REFRESH_OVERLAY);
    }

    private void setOverlayColor(String hex) {
        prefs.edit().putString(DaemonService.KEY_OVERLAY_COLOR, hex).apply();
        refreshOverlayAndCliUi();
        sendOverlayAction(DaemonService.ACTION_REFRESH_OVERLAY);
    }

    private void setOverlayThickness(int dpVal) {
        prefs.edit().putInt(DaemonService.KEY_OVERLAY_THICKNESS, dpVal).apply();
        refreshOverlayAndCliUi();
        sendOverlayAction(DaemonService.ACTION_REFRESH_OVERLAY);
    }

    private void setToolPermission(String perm) {
        prefs.edit().putString(DaemonService.KEY_TOOL_PERMISSION, perm).apply();
        refreshOverlayAndCliUi();
    }

    private void applyPermissionPreset(boolean handsFree) {
        prefs.edit()
            .putString(DaemonService.KEY_TOOL_PERMISSION, handsFree ? "always-proceed" : "request-review")
            .putString(DaemonService.KEY_AGENT_MODE, handsFree ? "accept-edits" : "")
            .putString(DaemonService.KEY_ARTIFACT_POLICY, handsFree ? "always-proceed" : "asks-for-review")
            .putBoolean(DaemonService.KEY_ALLOW_NON_WORKSPACE, handsFree)
            .apply();
        refreshOverlayAndCliUi();
        applyCliSettingsNow();
    }

    private void applyCliSettingsNow() {
        String toolPerm = prefs.getString(DaemonService.KEY_TOOL_PERMISSION, "request-review");
        String agentMode = settingsAcceptEditsSwitch.isChecked() ? "accept-edits" : "";
        String artifactPolicy = settingsAutoArtifactsSwitch.isChecked() ? "always-proceed" : "asks-for-review";
        boolean allowOutside = settingsAllowOutsideSwitch.isChecked();

        prefs.edit()
            .putString(DaemonService.KEY_AGENT_MODE, agentMode)
            .putString(DaemonService.KEY_ARTIFACT_POLICY, artifactPolicy)
            .putBoolean(DaemonService.KEY_ALLOW_NON_WORKSPACE, allowOutside)
            .apply();

        new Thread(() -> {
            try {
                EngineManager.syncCliSettings(this, toolPerm, agentMode, artifactPolicy, allowOutside);
                EngineManager.writePhoneMemory(this, getDeviceName(), prefs.getString(KEY_ADB_PORT, "5555"));
                EngineManager.installAdbOverlayWrapper(this);
                EngineManager.installAndroidSkills(this);
                handler.post(() -> {
                    Toast.makeText(this, "Settings & skills synced!", Toast.LENGTH_SHORT).show();
                    if (DaemonService.isRunning()) {
                        stopDaemonService();
                        handler.postDelayed(this::startDaemonService, 600);
                    }
                });
            } catch (Exception e) {
                handler.post(() -> Toast.makeText(this, "Sync failed: " + e.getMessage(), Toast.LENGTH_LONG).show());
            }
        }).start();
    }

    private void refreshOverlayAndCliUi() {
        boolean canOverlay = Settings.canDrawOverlays(this);
        if (settingsOverlayBadge != null) {
            settingsOverlayBadge.setText(canOverlay
                ? "Overlay permission: ● Granted ✓"
                : "Overlay permission: ● Not granted (tap below to enable)");
            settingsOverlayBadge.setTextColor(Color.parseColor(canOverlay ? "#34D399" : "#FBBF24"));
        }
        if (settingsGrantOverlayBtn != null) {
            settingsGrantOverlayBtn.setText(canOverlay ? "Manage Overlay Permission" : "Grant Overlay Permission");
        }

        String mode = prefs.getString(DaemonService.KEY_OVERLAY_MODE, "auto");
        styleChip(modeAutoBtn, "auto".equals(mode));
        styleChip(modeAlwaysBtn, "always".equals(mode));
        styleChip(modeOffBtn, "off".equals(mode));

        String colorHex = prefs.getString(DaemonService.KEY_OVERLAY_COLOR, "#3B82F6");
        styleChip(colorBlueBtn, "#3B82F6".equalsIgnoreCase(colorHex) || "#8AB4F8".equalsIgnoreCase(colorHex));
        styleChip(colorGreenBtn, "#34D399".equalsIgnoreCase(colorHex));
        styleChip(colorAmberBtn, "#FBBF24".equalsIgnoreCase(colorHex));
        styleChip(colorPurpleBtn, "#A78BFA".equalsIgnoreCase(colorHex));

        int thick = prefs.getInt(DaemonService.KEY_OVERLAY_THICKNESS, 5);
        styleChip(thickThinBtn, thick <= 3);
        styleChip(thickMedBtn, thick > 3 && thick <= 6);
        styleChip(thickThickBtn, thick > 6);

        String spinDir = prefs.getString(DaemonService.KEY_OVERLAY_SPIN, "auto");
        styleChip(spinAutoBtn, "auto".equals(spinDir));
        styleChip(spinCwBtn, "cw".equals(spinDir));
        styleChip(spinCcwBtn, "ccw".equals(spinDir));

        boolean storageOk = hasAllFilesAccess();
        lastStorageGranted = storageOk;
        if (settingsStorageBadge != null) {
            settingsStorageBadge.setText(storageOk
                ? "Storage access: ● Granted ✓ (/root/shared active)"
                : "Storage access: ● Not granted (tap below to enable)");
            settingsStorageBadge.setTextColor(Color.parseColor(storageOk ? "#10B981" : "#FBBF24"));
        }
        if (settingsGrantStorageBtn != null) {
            settingsGrantStorageBtn.setVisibility(storageOk ? View.GONE : View.VISIBLE);
        }

        if (settingsOverlayPillSwitch != null) {
            settingsOverlayPillSwitch.setChecked(prefs.getBoolean(DaemonService.KEY_OVERLAY_PILL, true));
        }
        if (settingsCaptureFlashSwitch != null) {
            settingsCaptureFlashSwitch.setChecked(prefs.getBoolean(DaemonService.KEY_OVERLAY_CAPTURE_FLASH, true));
        }

        if (settingsAcceptEditsSwitch != null) {
            settingsAcceptEditsSwitch.setChecked("accept-edits".equals(prefs.getString(DaemonService.KEY_AGENT_MODE, "")));
        }
        if (settingsAutoArtifactsSwitch != null) {
            settingsAutoArtifactsSwitch.setChecked("always-proceed".equals(prefs.getString(DaemonService.KEY_ARTIFACT_POLICY, "asks-for-review")));
        }
        if (settingsAllowOutsideSwitch != null) {
            settingsAllowOutsideSwitch.setChecked(prefs.getBoolean(DaemonService.KEY_ALLOW_NON_WORKSPACE, false));
        }
    }

    private void sendOverlayAction(String action) {
        Intent i = new Intent(this, DaemonService.class);
        i.setAction(action);
        startService(i);
    }

    private LinearLayout makeChipRow() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(6);
        row.setLayoutParams(lp);
        return row;
    }

    private LinearLayout.LayoutParams chipLp(boolean withEndMargin) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(36), 1f);
        if (withEndMargin) lp.rightMargin = dp(6);
        return lp;
    }

    private Button makeChipBtn(String label, View.OnClickListener listener) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextSize(11f);
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setMinHeight(0);
        b.setMinimumHeight(0);
        b.setPadding(dp(6), 0, dp(6), 0);
        b.setSingleLine(true);
        b.setTextColor(Color.parseColor("#9CA3AF"));
        b.setBackground(pillDrawable("#141418", "#232328", 10));
        b.setOnClickListener(listener);
        return b;
    }

    private void styleChip(Button b, boolean selected) {
        if (b == null) return;
        if (selected) {
            b.setTextColor(Color.parseColor("#ECECEF"));
            b.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            b.setBackground(pillDrawable("#23232B", "#3F3F4A", 10));
        } else {
            b.setTextColor(Color.parseColor("#9CA3AF"));
            b.setTypeface(null, Typeface.NORMAL);
            b.setBackground(pillDrawable("#141418", "#232328", 10));
        }
    }

    private void closeSettingsView() {
        stopAdbDiscovery();
        settingsView.setVisibility(View.GONE);
        workspaceView.setVisibility(View.VISIBLE);
    }

    private void refreshSettingsStatus() {
        boolean on = DaemonService.isRunning();
        settingsAgentStatus.setText(on ? "Agent: ● Online (" + getDeviceName() + ")" : "Agent: ● Offline");
        settingsAgentStatus.setTextColor(Color.parseColor(on ? "#34D399" : "#9CA3AF"));
        settingsAgentToggleBtn.setText(on ? "Stop" : "Start");
    }

    private void checkAdbStatusAsync() {
        settingsAdbBadge.setText("Checking self-ADB...");
        settingsAdbBadge.setTextColor(Color.parseColor("#9CA3AF"));
        new Thread(() -> {
            try {
                String res = EngineManager.getAdbDevices(this);
                boolean connected = res.contains("127.0.0.1:") && res.contains("\tdevice");
                handler.post(() -> {
                    if (connected) {
                        settingsAdbBadge.setText("Self-ADB: ● Connected (phone control active)");
                        settingsAdbBadge.setTextColor(Color.parseColor("#34D399"));
                    } else {
                        settingsAdbBadge.setText("Self-ADB: ● Not connected yet");
                        settingsAdbBadge.setTextColor(Color.parseColor("#FBBF24"));
                    }
                });
            } catch (Exception e) {
                handler.post(() -> {
                    settingsAdbBadge.setText("Self-ADB check error: " + e.getMessage());
                    settingsAdbBadge.setTextColor(Color.parseColor("#F87171"));
                });
            }
        }).start();
    }

    private void runAdbPairOrConnect(boolean reconnectOnly) {
        String pp = reconnectOnly ? "" : settingsPairPort.getText().toString().trim();
        String pc = reconnectOnly ? "" : settingsPairCode.getText().toString().trim();
        String cp = settingsConnPort.getText().toString().replaceAll("[^0-9]", "");
        if (cp.isEmpty() || cp.length() > 5) cp = "5555";
        prefs.edit().putString(KEY_ADB_PORT, cp).apply();

        final String connPortFinal = cp;
        settingsAdbOutput.setVisibility(View.VISIBLE);
        settingsAdbOutput.setTextColor(Color.parseColor("#8AB4F8"));
        settingsAdbOutput.setText("Connecting self-ADB...");

        new Thread(() -> {
            try {
                String out = EngineManager.pairAndConnectAdb(this, pp, pc, connPortFinal).trim();
                boolean ok = (out.contains("connected to") || out.contains("already connected") || out.contains("Successfully paired"))
                    && !out.contains("Failed") && !out.contains("cannot connect");
                handler.post(() -> {
                    settingsAdbOutput.setTextColor(Color.parseColor(ok ? "#34D399" : "#F87171"));
                    settingsAdbOutput.setText(out.isEmpty() ? "No output" : out);
                    checkAdbStatusAsync();
                });
            } catch (Exception e) {
                handler.post(() -> {
                    settingsAdbOutput.setTextColor(Color.parseColor("#F87171"));
                    settingsAdbOutput.setText("Error: " + e.getMessage());
                });
            }
        }).start();
    }

    private void runMobileDataAdbSetup() {
        String cp = settingsConnPort.getText().toString().replaceAll("[^0-9]", "");
        if (cp.isEmpty() || cp.length() > 5) cp = "5555";
        final String currentPort = cp;

        settingsAdbOutput.setVisibility(View.VISIBLE);
        settingsAdbOutput.setTextColor(Color.parseColor("#8AB4F8"));
        settingsAdbOutput.setText("Enabling persistent tcpip 5555 & anti-kill...");

        new Thread(() -> {
            try {
                String out = EngineManager.enableMobileDataAdbAndOptimize(this, currentPort).trim();
                boolean authorized = out.contains("127.0.0.1:5555\tdevice");
                boolean unauth = out.contains("unauthorized");
                boolean switched = out.contains("restarting in TCP mode port: 5555") || authorized;
                if (switched) {
                    prefs.edit().putString(KEY_ADB_PORT, "5555").apply();
                }
                handler.post(() -> {
                    if (switched) {
                        settingsConnPort.setText("5555");
                    }
                    String msg = out.isEmpty() ? "Done" : out;
                    if (unauth) {
                        msg += "\n\nTip: Tap 'Always allow' on the USB debugging prompt, then tap Reconnect.";
                    }
                    settingsAdbOutput.setTextColor(Color.parseColor(authorized ? "#34D399" : (switched ? "#FBBF24" : "#F87171")));
                    settingsAdbOutput.setText(msg);
                    checkAdbStatusAsync();
                });
            } catch (Exception e) {
                handler.post(() -> {
                    settingsAdbOutput.setTextColor(Color.parseColor("#F87171"));
                    settingsAdbOutput.setText("Error: " + e.getMessage());
                });
            }
        }).start();
    }

    private void startAdbDiscovery() {
        if (adbDiscovery != null) return;
        adbDiscovery = new AdbDiscoveryHelper(this, new AdbDiscoveryHelper.Listener() {
            @Override
            public void onPairingPortFound(int port) {
                if (settingsPairPort.getText().toString().trim().isEmpty()) {
                    settingsPairPort.setText(String.valueOf(port));
                }
                settingsNsdHint.setText("Detected Wireless Debugging pairing port: " + port);
                settingsNsdHint.setTextColor(Color.parseColor("#10B981"));
                PairingNotificationHelper.showPairingInputNotification(MainActivity.this, port);
            }

            @Override
            public void onConnectPortFound(int port) {
                String current = settingsConnPort.getText().toString().trim();
                if (current.isEmpty() || "5555".equals(current)) {
                    settingsConnPort.setText(String.valueOf(port));
                }
                prefs.edit().putInt(PairingNotificationHelper.KEY_LAST_CONNECT_PORT, port).apply();
                settingsNsdHint.setText("Detected Wireless Debugging connection port: " + port);
                settingsNsdHint.setTextColor(Color.parseColor("#10B981"));
            }
        });
        adbDiscovery.start();
    }

    private void stopAdbDiscovery() {
        if (adbDiscovery != null) {
            adbDiscovery.stop();
            adbDiscovery = null;
        }
    }

    private void refreshOnboardingState() {
        boolean installed = EngineManager.isEngineInstalled(this);
        boolean loggedIn = EngineManager.isLoggedIn(this);
        if (installed) {
            setupProgress.setProgress(100);
            setupStatusText.setText("Engine installed ✓");
            setupStatusText.setTextColor(Color.parseColor("#34D399"));
            installEngineBtn.setText("Reinstall Engine");
        }
        cliLoginBtn.setEnabled(installed);
        if (loggedIn) {
            cliLoginBtn.setText("Signed in ✓ (Switch Account)");
        }
        finishSetupBtn.setEnabled(installed && loggedIn);
        finishSetupBtn.setAlpha(installed && loggedIn ? 1.0f : 0.45f);
    }

    private void runEngineInstall() {
        installEngineBtn.setEnabled(false);
        new Thread(() -> {
            try {
                EngineManager.installEngine(this, (pct, msg) -> handler.post(() -> {
                    setupProgress.setProgress(pct);
                    setupStatusText.setText(msg);
                }));
                handler.post(() -> {
                    installEngineBtn.setEnabled(true);
                    refreshOnboardingState();
                    Toast.makeText(this, "Engine installed!", Toast.LENGTH_SHORT).show();
                });
            } catch (Exception e) {
                handler.post(() -> {
                    installEngineBtn.setEnabled(true);
                    setupStatusText.setText("Error: " + e.getMessage());
                    setupStatusText.setTextColor(Color.parseColor("#F87171"));
                });
            }
        }).start();
    }

    private void startCliLogin() {
        cliLoginBtn.setEnabled(false);
        authCodeRow.setVisibility(View.VISIBLE);
        loginStatusText.setVisibility(View.VISIBLE);
        loginStatusText.setTextColor(Color.parseColor("#8AB4F8"));
        loginStatusText.setText("Starting Google sign-in...");
        new Thread(() -> {
            try {
                if (loginProcess != null) loginProcess.destroyForcibly();
                loginProcess = EngineManager.createProotProcess(this, "agy login").start();
                loginStdin = new BufferedWriter(new OutputStreamWriter(loginProcess.getOutputStream()));
                BufferedReader br = new BufferedReader(new InputStreamReader(loginProcess.getInputStream()));
                String line;
                boolean opened = false;
                while ((line = br.readLine()) != null) {
                    String trimmed = line.trim();
                    if (!opened && trimmed.startsWith("https://accounts.google.com/")) {
                        opened = true;
                        handler.post(() -> {
                            loginStatusText.setTextColor(Color.parseColor("#8AB4F8"));
                            loginStatusText.setText("Opening Google Sign-In in browser... Paste the code below.");
                            openInCustomTab(trimmed);
                        });
                    }
                    if (trimmed.contains("Error:") || trimmed.contains("failed")) {
                        final String errLine = trimmed;
                        handler.post(() -> {
                            loginStatusText.setTextColor(Color.parseColor("#F87171"));
                            loginStatusText.setText(errLine);
                        });
                    }
                    if (trimmed.contains("Signed in as")) {
                        final String okLine = trimmed;
                        handler.post(() -> {
                            cliLoginBtn.setEnabled(true);
                            authCodeRow.setVisibility(View.GONE);
                            loginStatusText.setTextColor(Color.parseColor("#34D399"));
                            loginStatusText.setText(okLine);
                            refreshOnboardingState();
                            refreshMode();
                        });
                    }
                }
                handler.post(() -> cliLoginBtn.setEnabled(true));
            } catch (Exception e) {
                handler.post(() -> {
                    cliLoginBtn.setEnabled(true);
                    loginStatusText.setTextColor(Color.parseColor("#F87171"));
                    loginStatusText.setText("Login error: " + e.getMessage());
                    Toast.makeText(this, "Login error: " + e.getMessage(), Toast.LENGTH_LONG).show();
                });
            }
        }).start();
    }

    private void submitAuthCode() {
        String code = authCodeInput.getText().toString().trim();
        if (code.isEmpty() || loginStdin == null) return;
        loginStatusText.setVisibility(View.VISIBLE);
        loginStatusText.setTextColor(Color.parseColor("#8AB4F8"));
        loginStatusText.setText("Verifying...");
        new Thread(() -> {
            try {
                loginStdin.write(code + "\n");
                loginStdin.flush();
            } catch (Exception e) {
                handler.post(() -> {
                    loginStatusText.setTextColor(Color.parseColor("#F87171"));
                    loginStatusText.setText("Error: " + e.getMessage());
                    Toast.makeText(this, "Error: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                });
            }
        }).start();
    }

    private void showLogsDialog() {
        StringBuilder sb = new StringBuilder();
        File f = EngineManager.getLogFile(this);
        if (f.exists()) {
            try (BufferedReader br = new BufferedReader(new InputStreamReader(new FileInputStream(f), StandardCharsets.UTF_8))) {
                String line;
                while ((line = br.readLine()) != null) sb.append(line).append('\n');
            } catch (Exception e) {
                sb.append("Error reading log: ").append(e.getMessage());
            }
        } else {
            sb.append("No daemon logs yet.");
        }
        new AlertDialog.Builder(this)
            .setTitle("Agent Logs")
            .setMessage(sb.length() > 4000 ? sb.substring(sb.length() - 4000) : sb.toString())
            .setPositiveButton("OK", null)
            .show();
    }

    private void startDaemonService() {
        Intent i = new Intent(this, DaemonService.class);
        i.setAction(DaemonService.ACTION_START);
        i.putExtra(DaemonService.EXTRA_DEVICE_NAME, getDeviceName());
        i.putExtra(DaemonService.EXTRA_ADB_PORT, prefs.getString(KEY_ADB_PORT, "5555"));
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(i);
        } else {
            startService(i);
        }
    }

    private void stopDaemonService() {
        Intent i = new Intent(this, DaemonService.class);
        i.setAction(DaemonService.ACTION_STOP);
        startService(i);
    }

    private void updateDaemonUi(boolean isRunning) {
        if (devicePillBtn != null) {
            setDevicePillState(isRunning ? "#34D399" : "#71717A", getDeviceName());
        }
        if (settingsView != null && settingsView.getVisibility() == View.VISIBLE) {
            refreshSettingsStatus();
        }
    }

    private void setDevicePillState(String dotColorHex, String deviceName) {
        String text = "● " + deviceName;
        SpannableString span = new SpannableString(text);
        span.setSpan(new ForegroundColorSpan(Color.parseColor(dotColorHex)),
            0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        span.setSpan(new ForegroundColorSpan(Color.parseColor("#D4D4D8")),
            1, text.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        devicePillBtn.setText(span);
    }

    private Button makeGhostIconBtn(String glyph) {
        Button b = new Button(this);
        b.setText(glyph);
        b.setAllCaps(false);
        b.setTextSize(15f);
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setMinHeight(0);
        b.setMinimumHeight(0);
        b.setPadding(0, 0, 0, 0);
        b.setTextColor(Color.parseColor("#9CA3AF"));
        GradientDrawable pressed = new GradientDrawable();
        pressed.setColor(Color.parseColor("#1E1E24"));
        pressed.setCornerRadius(dp(8));
        GradientDrawable idle = new GradientDrawable();
        idle.setColor(Color.TRANSPARENT);
        idle.setCornerRadius(dp(8));
        StateListDrawable bg = new StateListDrawable();
        bg.addState(new int[]{android.R.attr.state_pressed}, pressed);
        bg.addState(new int[]{}, idle);
        b.setBackground(bg);
        b.setStateListAnimator(null);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(32), dp(32));
        lp.leftMargin = dp(4);
        b.setLayoutParams(lp);
        return b;
    }

    private void openInCustomTab(String url) {
        try {
            Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            Bundle extras = new Bundle();
            extras.putBinder("android.support.customtabs.extra.SESSION", null);
            i.putExtras(extras);
            i.putExtra("android.support.customtabs.extra.TOOLBAR_COLOR", Color.parseColor("#111114"));
            startActivity(i);
        } catch (Exception e) {
            Toast.makeText(this, "No browser available", Toast.LENGTH_SHORT).show();
        }
    }

    private void openDeveloperOptions() {
        startAdbDiscovery();
        PairingNotificationHelper.showPairingInputNotification(this, 0);
        try {
            startActivity(new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS));
        } catch (Exception e) {
            startActivity(new Intent(Settings.ACTION_SETTINGS));
        }
    }

    private void configureWebView(WebView wv) {
        WebSettings s = wv.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setAllowFileAccess(true);
        s.setUseWideViewPort(true);
        s.setLoadWithOverviewMode(true);
        s.setBuiltInZoomControls(false);
        s.setDisplayZoomControls(false);

        CookieManager cm = CookieManager.getInstance();
        cm.setAcceptCookie(true);
        cm.setAcceptThirdPartyCookies(wv, true);

        wv.setBackgroundColor(Color.parseColor("#0B0B0D"));
        wv.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                String host = request.getUrl().getHost();
                if (host != null && (host.endsWith("google.com") || host.endsWith("googleapis.com")
                        || host.endsWith("gstatic.com") || host.endsWith("googleusercontent.com"))) {
                    return false;
                }
                openInCustomTab(request.getUrl().toString());
                return true;
            }
        });

        wv.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView w, ValueCallback<Uri[]> cb, FileChooserParams params) {
                if (fileCallback != null) fileCallback.onReceiveValue(null);
                fileCallback = cb;
                try {
                    startActivityForResult(params.createIntent(), REQ_FILE_CHOOSER);
                } catch (Exception e) {
                    fileCallback = null;
                    return false;
                }
                return true;
            }
        });
    }

    private String getDeviceName() {
        return prefs.getString(KEY_DEVICE_NAME, EngineManager.getDefaultDeviceName(this));
    }

    private LinearLayout makeCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(pillDrawable("#151519", "#24242A", 14));
        card.setPadding(dp(16), dp(14), dp(16), dp(14));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(14);
        card.setLayoutParams(lp);
        return card;
    }

    private TextView makeCardTitle(String t) {
        TextView tv = new TextView(this);
        tv.setText(t);
        tv.setTextColor(Color.parseColor("#ECECEF"));
        tv.setTextSize(15.5f);
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        tv.setPadding(0, dp(2), 0, dp(4));
        return tv;
    }

    private TextView makeCardDesc(String t) {
        TextView tv = new TextView(this);
        tv.setText(t);
        tv.setTextColor(Color.parseColor("#9CA3AF"));
        tv.setTextSize(12.5f);
        tv.setPadding(0, 0, 0, dp(10));
        return tv;
    }

    private TextView makeFieldLabel(String t) {
        TextView tv = new TextView(this);
        tv.setText(t);
        tv.setTextColor(Color.parseColor("#D4D4D8"));
        tv.setTextSize(12f);
        tv.setPadding(0, dp(10), 0, dp(2));
        return tv;
    }

    private Button makePrimaryBtn(String t) {
        Button b = new Button(this);
        b.setText(t);
        b.setAllCaps(false);
        b.setTextColor(Color.parseColor("#0B0B0D"));
        b.setTypeface(null, Typeface.BOLD);
        b.setBackground(pillDrawable("#ECECEF", "#ECECEF", 10));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(44));
        lp.topMargin = dp(10);
        b.setLayoutParams(lp);
        return b;
    }

    private Button makeSecondaryBtn(String t) {
        Button b = new Button(this);
        b.setText(t);
        b.setAllCaps(false);
        b.setTextColor(Color.parseColor("#ECECEF"));
        b.setBackground(pillDrawable("#1E1E24", "#2C2C34", 10));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(44));
        lp.topMargin = dp(8);
        b.setLayoutParams(lp);
        return b;
    }

    private Button makeHeaderBtn(String t) {
        Button b = new Button(this);
        b.setText(t);
        b.setAllCaps(false);
        b.setTextSize(12f);
        b.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setMinHeight(0);
        b.setMinimumHeight(0);
        b.setTextColor(Color.parseColor("#ECECEF"));
        b.setBackground(pillDrawable("#1A1A1F", "#2C2C34", 10));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, dp(32));
        lp.leftMargin = dp(8);
        b.setLayoutParams(lp);
        b.setPadding(dp(12), 0, dp(12), 0);
        return b;
    }

    private EditText makeInput(String hint) {
        EditText et = new EditText(this);
        et.setHint(hint);
        et.setHintTextColor(Color.parseColor("#71717A"));
        et.setTextColor(Color.parseColor("#ECECEF"));
        et.setTextSize(13f);
        et.setSingleLine(true);
        et.setBackground(pillDrawable("#1A1A20", "#2C2C34", 10));
        et.setPadding(dp(14), dp(12), dp(14), dp(12));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(4);
        et.setLayoutParams(lp);
        return et;
    }

    private GradientDrawable pillDrawable(String fillHex, String strokeHex) {
        return pillDrawable(fillHex, strokeHex, 14);
    }

    private GradientDrawable pillDrawable(String fillHex, String strokeHex, int radiusDp) {
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(Color.parseColor(fillHex));
        gd.setStroke(dp(1), Color.parseColor(strokeHex));
        gd.setCornerRadius(dp(radiusDp));
        return gd;
    }

    private void applyResponsiveLayout() {
        boolean compact = getResources().getConfiguration().screenWidthDp < 540;
        if (brandMarkView != null) {
            brandMarkView.setVisibility(compact ? View.GONE : View.VISIBLE);
        }
        if (brandTitleText != null) {
            brandTitleText.setVisibility(compact ? View.GONE : View.VISIBLE);
        }
        if (devicePillBtn != null) {
            devicePillBtn.setMaxWidth(dp(compact ? 210 : 280));
            LinearLayout.LayoutParams pillLp = (LinearLayout.LayoutParams) devicePillBtn.getLayoutParams();
            pillLp.leftMargin = compact ? 0 : dp(12);
            devicePillBtn.setLayoutParams(pillLp);
        }
        if (reloadHeaderBtn != null) {
            LinearLayout.LayoutParams rLp = (LinearLayout.LayoutParams) reloadHeaderBtn.getLayoutParams();
            rLp.width = dp(32);
            rLp.height = dp(32);
            reloadHeaderBtn.setPadding(0, 0, 0, 0);
            reloadHeaderBtn.setLayoutParams(rLp);
        }
        if (settingsHeaderBtn != null) {
            LinearLayout.LayoutParams sLp = (LinearLayout.LayoutParams) settingsHeaderBtn.getLayoutParams();
            settingsHeaderBtn.setText("⚙");
            settingsHeaderBtn.setTextSize(15f);
            sLp.width = dp(32);
            sLp.height = dp(32);
            settingsHeaderBtn.setPadding(0, 0, 0, 0);
            settingsHeaderBtn.setLayoutParams(sLp);
        }

        int hPad = compact ? dp(16) : Math.max(dp(24), (getResources().getDisplayMetrics().widthPixels * 18) / 100);
        if (onboardingContainer != null) {
            FrameLayout.LayoutParams ocLp = (FrameLayout.LayoutParams) onboardingContainer.getLayoutParams();
            ocLp.width = ViewGroup.LayoutParams.MATCH_PARENT;
            ocLp.gravity = Gravity.CENTER_HORIZONTAL;
            onboardingContainer.setLayoutParams(ocLp);
            onboardingContainer.setPadding(hPad, dp(24), hPad, dp(28));
        }
        if (settingsContent != null) {
            FrameLayout.LayoutParams scLp = (FrameLayout.LayoutParams) settingsContent.getLayoutParams();
            scLp.width = ViewGroup.LayoutParams.MATCH_PARENT;
            scLp.gravity = Gravity.CENTER_HORIZONTAL;
            settingsContent.setLayoutParams(scLp);
            settingsContent.setPadding(hPad, dp(16), hPad, dp(28));
        }
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        applyResponsiveLayout();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_FILE_CHOOSER && fileCallback != null) {
            Uri[] results = WebChromeClient.FileChooserParams.parseResult(resultCode, data);
            fileCallback.onReceiveValue(results);
            fileCallback = null;
        }
    }

    @Override
    public void onBackPressed() {
        if (settingsView != null && settingsView.getVisibility() == View.VISIBLE) {
            closeSettingsView();
        } else if (workspaceView != null && workspaceView.getVisibility() == View.VISIBLE && webView.canGoBack()) {
            webView.goBack();
        } else {
            super.onBackPressed();
        }
    }

    @Override
    protected void onDestroy() {
        stopAdbDiscovery();
        try { unregisterReceiver(statusReceiver); } catch (Exception ignored) {}
        try { unregisterReceiver(pairingReceiver); } catch (Exception ignored) {}
        if (isFinishing() && prefs.getBoolean(KEY_STOP_ON_EXIT, true)) {
            stopDaemonService();
        }
        super.onDestroy();
    }

    private void requestStorageAccess() {
        if (Build.VERSION.SDK_INT >= 30) {
            try {
                Intent i = new Intent("android.settings.MANAGE_APP_ALL_FILES_ACCESS_PERMISSION");
                i.setData(Uri.parse("package:" + getPackageName()));
                startActivity(i);
                return;
            } catch (Exception ignored) {}
        }
        requestPermissions(new String[] {
            android.Manifest.permission.READ_EXTERNAL_STORAGE,
            android.Manifest.permission.WRITE_EXTERNAL_STORAGE
        }, 102);
        EngineManager.ensureSharedStorageDir();
    }

    private boolean hasAllFilesAccess() {
        if (Build.VERSION.SDK_INT >= 30) {
            return Environment.isExternalStorageManager();
        }
        return checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED;
    }

    private void openSharedFolder() {
        EngineManager.ensureSharedStorageDir();
        File dir = EngineManager.getSharedStorageDir();
        Uri docUri = Uri.parse("content://com.android.externalstorage.documents/document/primary%3APocketAGY");
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW);
            intent.setDataAndType(docUri, "vnd.android.document/directory");
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(intent);
            return;
        } catch (Exception ignored) {}
        try {
            Intent myFiles = getPackageManager().getLaunchIntentForPackage("com.sec.android.app.myfiles");
            if (myFiles != null) {
                startActivity(myFiles);
                Toast.makeText(this, "Open Internal storage -> PocketAGY", Toast.LENGTH_LONG).show();
                return;
            }
        } catch (Exception ignored) {}
        try {
            if (Build.VERSION.SDK_INT >= 26) {
                Intent tree = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
                tree.putExtra(DocumentsContract.EXTRA_INITIAL_URI, docUri);
                startActivity(tree);
                return;
            }
        } catch (Exception ignored) {}
        Toast.makeText(this, "Shared folder: " + dir.getAbsolutePath(), Toast.LENGTH_LONG).show();
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
