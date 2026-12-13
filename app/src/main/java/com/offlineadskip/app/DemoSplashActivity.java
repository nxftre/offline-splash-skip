package com.offlineadskip.app;

import android.app.Activity;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

/**
 * 纯本地自检页：模拟一个带倒计时的封面广告。
 * 服务应在倒计时仍在走动时就立即点击右上角「跳过广告」（发现即点）。
 */
public class DemoSplashActivity extends Activity {

    private TextView statusView;
    private Button skipButton;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private int remaining = 8;
    private boolean finished = false;

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            if (finished) {
                return;
            }
            remaining--;
            if (remaining > 0) {
                skipButton.setText(getString(R.string.demo_skip).replace("8", String.valueOf(remaining)));
                statusView.setText(getString(R.string.demo_instant_status, remaining));
                handler.postDelayed(this, 1000L);
            } else {
                skipButton.setText("跳过广告");
                statusView.setText("倒计时结束，跳过按钮已就绪");
            }
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_demo_splash);

        statusView = (TextView) findViewById(R.id.tv_demo_status);
        skipButton = (Button) findViewById(R.id.btn_demo_skip);
        Button downloadButton = (Button) findViewById(R.id.btn_demo_download);

        statusView.setText(getString(R.string.demo_instant_status, remaining));
        skipButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                onSkipped();
            }
        });
        downloadButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Toast.makeText(DemoSplashActivity.this,
                        "误触防护：该按钮含屏蔽词，服务不会自动点击", Toast.LENGTH_SHORT).show();
            }
        });
        handler.postDelayed(tick, 1000L);
    }

    private void onSkipped() {
        if (finished) {
            return;
        }
        finished = true;
        handler.removeCallbacks(tick);
        Toast.makeText(this, R.string.demo_clicked_manual, Toast.LENGTH_SHORT).show();
        finish();
    }

    @Override
    protected void onDestroy() {
        finished = true;
        handler.removeCallbacks(tick);
        super.onDestroy();
    }
}
