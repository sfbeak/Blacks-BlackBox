package org.litespace.probe.client;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.Message;
import android.os.Messenger;
import android.os.RemoteException;
import android.os.SystemClock;
import android.text.InputType;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.security.SecureRandom;
import java.util.Locale;

public class ProbeActivity extends Activity {
    private static final String SERVICE = "org.litespace.probe.service";
    private static final ComponentName COMPONENT = new ComponentName(SERVICE, SERVICE + ".EchoService");
    private static final long TIMEOUT_MS = 10_000;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final SecureRandom random = new SecureRandom();
    private EditText marker;
    private Button missing, verify;
    private TextView results;
    private String expected;
    private int completed;
    private Attempt active;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        ScrollView scroll = new ScrollView(this);
        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (20 * getResources().getDisplayMetrics().density);
        column.setPadding(pad, pad, pad, pad);
        scroll.addView(column);
        TextView help = new TextView(this);
        help.setText("先按包名和动作绑定，再按显式组件绑定。每轮限时 10 秒。\n缺失检查还需核对容器路由记录。");
        column.addView(help);
        missing = new Button(this);
        missing.setText("检查 B 缺失 · 各 1 次");
        missing.setOnClickListener(v -> start(null));
        column.addView(missing);
        marker = new EditText(this);
        marker.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        marker.setImeOptions(EditorInfo.IME_FLAG_FORCE_ASCII | EditorInfo.IME_ACTION_DONE);
        marker.setHint("输入本空间 B 显示的 12 位标记");
        marker.setSingleLine();
        marker.setSaveEnabled(false);
        column.addView(marker);
        verify = new Button(this);
        verify.setText("核验同空间响应 · 各 5 次");
        verify.setOnClickListener(v -> start(marker.getText().toString().trim().toLowerCase(Locale.ROOT)));
        column.addView(verify);
        results = new TextView(this);
        results.setTextSize(16);
        column.addView(results);
        setContentView(scroll);
    }

    private void start(String value) {
        if (value != null && !value.matches("[0-9a-f]{12}")) {
            marker.setError("请输入 12 位标记。请切到英文键盘，只输入数字 0–9 和字母 a–f。");
            return;
        }
        expected = value;
        completed = 0;
        results.setText("");
        setBusy(true);
        next();
    }

    private void setBusy(boolean busy) {
        missing.setEnabled(!busy);
        verify.setEnabled(!busy);
        marker.setEnabled(!busy);
    }

    private void next() {
        int repeat = expected == null ? 1 : 5;
        if (completed == repeat * 2) {
            results.append(expected == null ? "两次均不可用，请核对路由。" : "10 次响应均正确。");
            setBusy(false);
            return;
        }
        boolean explicit = completed >= repeat;
        results.append((explicit ? "显式 " : "动作 ") + (completed % repeat + 1) + "  ");
        active = new Attempt();
        active.bind(explicit ? new Intent().setComponent(COMPONENT)
                : new Intent("org.litespace.probe.ECHO").setPackage(SERVICE));
    }

    @Override protected void onDestroy() {
        main.removeCallbacksAndMessages(null);
        if (active != null) active.release();
        super.onDestroy();
    }

    private final class Attempt implements ServiceConnection {
        private final long nonce = random.nextLong();
        private final long started = SystemClock.elapsedRealtime();
        private final Runnable timeout = () -> done("超时", false);
        private boolean registered;
        private boolean packageFound;
        private boolean resolved;

        void bind(Intent intent) {
            main.postDelayed(timeout, TIMEOUT_MS);
            PackageManager pm = getPackageManager();
            try {
                try {
                    packageFound = pm.getPackageInfo(SERVICE, 0) != null;
                } catch (PackageManager.NameNotFoundException ignored) {
                    packageFound = false;
                }
                ResolveInfo info = pm.resolveService(intent, 0);
                resolved = info != null && info.serviceInfo != null
                        && SERVICE.equals(info.serviceInfo.packageName)
                        && COMPONENT.getClassName().equals(info.serviceInfo.name);
                results.append((packageFound ? "有包" : "无包") + (resolved ? " · 已解析" : " · 未解析") + " · ");
                if (info != null && !resolved) {
                    done("目标不符，停止", false);
                    return;
                }
                // A negative lookup must still exercise the actual bind path.
                registered = true;
                if (!bindService(intent, this, BIND_AUTO_CREATE)) {
                    done("服务不可用（绑定被拒绝）", expected == null && !packageFound && !resolved);
                }
            } catch (SecurityException denied) {
                done("权限拒绝", false);
            } catch (RuntimeException failed) {
                done("查询或绑定异常", false);
            }
        }

        @Override public void onServiceConnected(ComponentName name, IBinder binder) {
            if (active != this) return;
            if (!COMPONENT.equals(name) || expected == null) {
                done("意外连接，停止", false);
                return;
            }
            if (binder == null) {
                done("空绑定", false);
                return;
            }
            Message request = Message.obtain();
            request.what = 1;
            request.getData().putLong("nonce", nonce);
            request.replyTo = new Messenger(new Handler(Looper.getMainLooper(), this::receive));
            try {
                new Messenger(binder).send(request);
            } catch (RemoteException failed) {
                done("发送失败", false);
            }
        }

        private boolean receive(Message reply) {
            if (active != this) return true;
            Bundle data = reply.getData();
            if (reply.what != 1) done("服务记录失败", false);
            else if (!data.containsKey("nonce") || data.getLong("nonce") != nonce) done("随机数不符", false);
            else if (!expected.equals(data.getString("marker"))) done("空间标记不符，停止", false);
            else if (!packageFound || !resolved) done("响应正确但查询不一致", false);
            else done("响应正确", true);
            return true;
        }

        @Override public void onNullBinding(ComponentName name) { done("空绑定", false); }
        @Override public void onBindingDied(ComponentName name) { done("绑定失效", false); }
        @Override public void onServiceDisconnected(ComponentName name) { done("连接中断", false); }

        private void done(String result, boolean passed) {
            if (active != this) return;
            long elapsed = SystemClock.elapsedRealtime() - started;
            if (elapsed >= TIMEOUT_MS) {
                result = "超时";
                passed = false;
            }
            release();
            results.append(result + " · " + elapsed + " ms\n");
            if (passed) {
                completed++;
                main.postDelayed(ProbeActivity.this::next, 250);
            } else {
                setBusy(false);
            }
        }

        private void release() {
            active = null;
            main.removeCallbacks(timeout);
            if (registered) {
                try {
                    unbindService(this);
                } catch (IllegalArgumentException ignored) {
                    // Android may discard the connection after an immediate rejection.
                }
            }
        }
    }
}
