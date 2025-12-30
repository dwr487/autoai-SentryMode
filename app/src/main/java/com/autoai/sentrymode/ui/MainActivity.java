package com.autoai.sentrymode.ui;

import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;
import com.autoai.sentrymode.R;
import com.autoai.sentrymode.repository.SentryRepository;
import com.autoai.sentrymode.utils.Logger;

/**
 * Main Activity for testing Sentry Mode
 */
public class MainActivity extends AppCompatActivity {
    private static final String TAG = "MainActivity";

    private SentryRepository sentryRepository;
    private TextView statusText;
    private Button btnStartLocal;
    private Button btnStartRemote;
    private Button btnStopLocal;
    private Button btnStopRemote;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        Logger.i(TAG, "MainActivity created");

        sentryRepository = SentryRepository.getInstance(this);

        initViews();
        setupListeners();
    }

    private void initViews() {
        statusText = findViewById(R.id.status_text);
        btnStartLocal = findViewById(R.id.btn_start_local);
        btnStartRemote = findViewById(R.id.btn_start_remote);
        btnStopLocal = findViewById(R.id.btn_stop_local);
        btnStopRemote = findViewById(R.id.btn_stop_remote);

        updateStatus("Ready");
    }

    private void setupListeners() {
        btnStartLocal.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Logger.i(TAG, "Start Local clicked");
                sentryRepository.startSentryLocal();
                updateStatus("Started (Local)");
            }
        });

        btnStartRemote.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Logger.i(TAG, "Start Remote clicked");
                sentryRepository.startSentryRemote();
                updateStatus("Started (Remote)");
            }
        });

        btnStopLocal.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Logger.i(TAG, "Stop Local clicked");
                sentryRepository.stopSentryLocal();
                updateStatus("Stopped (Local)");
            }
        });

        btnStopRemote.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Logger.i(TAG, "Stop Remote clicked");
                sentryRepository.stopSentryRemote();
                updateStatus("Stopped (Remote)");
            }
        });
    }

    private void updateStatus(String status) {
        statusText.setText("Status: " + status);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        Logger.i(TAG, "MainActivity destroyed");
    }
}
