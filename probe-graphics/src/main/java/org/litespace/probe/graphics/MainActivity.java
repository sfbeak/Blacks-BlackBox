package org.litespace.probe.graphics;

import android.app.Activity;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.view.Surface;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.widget.FrameLayout;
import android.widget.TextView;

public final class MainActivity extends Activity implements SurfaceHolder.Callback {
    private static native long create(Surface surface);
    private static native int draw(long renderer, int color);
    private static native void destroy(long renderer);

    private long renderer;
    private int touches;
    private int resumes = -1;
    private TextView status;
    private SharedPreferences data;
    private String splits;
    private String result = "等待 Vulkan 画面";

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        splits = SplitCheck.run(this);
        data = getSharedPreferences("graphics", MODE_PRIVATE);
        touches = data.getInt("touches", 0);
        FrameLayout root = new FrameLayout(this);
        SurfaceView surface = new SurfaceView(this);
        root.addView(surface);
        status = new TextView(this);
        status.setGravity(Gravity.CENTER);
        status.setTextSize(20);
        status.setTextColor(Color.WHITE);
        status.setOnClickListener(v -> {
            if (present(touches + 1)) {
                data.edit().putInt("touches", ++touches).apply();
            }
            showStatus();
        });
        root.addView(status);
        setContentView(root);
        try {
            System.loadLibrary("graphics");
            surface.getHolder().addCallback(this);
        } catch (UnsatisfiedLinkError missing) {
            result = "无法加载 ARM64 原生库";
        }
    }

    @Override protected void onResume() {
        super.onResume();
        resumes++;
        showStatus();
    }

    private boolean present(int color) {
        if (renderer == 0) return false;
        int code = draw(renderer, color);
        result = code == 0 ? "Vulkan · 已呈现" : "Vulkan · 错误 " + code;
        return code == 0;
    }

    private void showStatus() {
        status.setText(getString(R.string.status, BuildConfig.VERSION_CODE,
                getString(R.string.split_status) + "\n" + splits, result, touches, resumes));
    }

    @Override public void surfaceCreated(SurfaceHolder holder) {}

    @Override public void surfaceChanged(SurfaceHolder holder, int format, int width, int height) {
        surfaceDestroyed(holder);
        renderer = create(holder.getSurface());
        if (renderer == 0) result = "Vulkan 初始化失败";
        else present(touches);
        showStatus();
    }

    @Override public void surfaceDestroyed(SurfaceHolder holder) {
        if (renderer != 0) {
            destroy(renderer);
            renderer = 0;
        }
    }
}
