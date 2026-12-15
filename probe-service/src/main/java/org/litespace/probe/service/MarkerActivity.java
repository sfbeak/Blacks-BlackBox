package org.litespace.probe.service;

import android.app.Activity;
import android.content.SharedPreferences;
import android.view.Gravity;
import android.widget.TextView;

import java.util.UUID;

public class MarkerActivity extends Activity {
    @Override protected void onResume() {
        super.onResume();
        SharedPreferences state = getSharedPreferences("probe", MODE_PRIVATE);
        String marker = state.getString("marker", null);
        if (marker == null) {
            marker = UUID.randomUUID().toString().replace("-", "").substring(0, 12);
            if (!state.edit().putString("marker", marker).commit()) marker = null;
        }
        TextView status = new TextView(this);
        status.setTextSize(21);
        status.setGravity(Gravity.CENTER);
        status.setText(marker == null ? "标记保存失败，请停止测试" :
                "本空间标记\n" + marker + "\n\n累计收到 " + state.getInt("received", 0)
                        + " 次请求\n\n请手动在同空间 A 中输入标记。\n首次测试前，返回容器并长按 B 停止进程。");
        setContentView(status);
    }
}
