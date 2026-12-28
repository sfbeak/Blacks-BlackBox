package org.litespace.probe.client;

import android.content.ComponentName;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.SharedPreferences;
import android.content.pm.ResolveInfo;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.Message;
import android.os.Messenger;
import android.os.RemoteException;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.TextView;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.litespace.probe.service.EchoService;
import org.litespace.probe.service.MarkerActivity;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowPackageManager;

import java.util.concurrent.TimeUnit;

import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public class ProbeTest {
    private static final String B = "org.litespace.probe.service";
    private static final String ACTION = "org.litespace.probe.ECHO";
    private static final ComponentName COMPONENT = new ComponentName(B, B + ".EchoService");
    private Client client;
    private ViewGroup controls;
    private SharedPreferences state;

    // Only the Android binding step is simulated. Messages use the actual A and B handlers.
    public static class Client extends ProbeActivity {
        int actions, explicit, unbinds;
        boolean accepted;
        boolean silent;
        IBinder endpoint;

        @Override public boolean bindService(Intent intent, ServiceConnection c, int flags) {
            if (intent.getComponent() == null) {
                assertEquals(B, intent.getPackage());
                assertEquals(ACTION, intent.getAction());
                actions++;
            } else {
                assertEquals(COMPONENT, intent.getComponent());
                explicit++;
            }
            if (accepted && !silent) {
                if (endpoint == null) c.onNullBinding(COMPONENT);
                else c.onServiceConnected(COMPONENT, endpoint);
            }
            return accepted;
        }

        @Override public void unbindService(ServiceConnection c) { unbinds++; }
    }

    @Before public void setUp() {
        client = Robolectric.buildActivity(Client.class).setup().get();
        ViewGroup content = client.findViewById(android.R.id.content);
        controls = (ViewGroup) ((ViewGroup) content.getChildAt(0)).getChildAt(0);
        state = client.getSharedPreferences("probe", 0);
    }

    private String installB() {
        ShadowPackageManager pm = shadowOf(client.getPackageManager());
        ResolveInfo result = new ResolveInfo();
        result.serviceInfo = pm.addServiceIfNotPresent(COMPONENT);
        pm.addResolveInfoForIntent(new Intent(ACTION).setPackage(B), result);
        pm.addResolveInfoForIntent(new Intent().setComponent(COMPONENT), result);
        Robolectric.buildActivity(MarkerActivity.class).setup().get();
        client.accepted = true;
        client.endpoint = Robolectric.buildService(EchoService.class).create().get().onBind(new Intent());
        return state.getString("marker", null);
    }

    private String run(String marker, int seconds) {
        if (marker != null) ((EditText) controls.getChildAt(2)).setText(marker);
        controls.getChildAt(marker == null ? 1 : 3).performClick();
        shadowOf(Looper.getMainLooper()).idleFor(seconds, TimeUnit.SECONDS);
        assertTrue(controls.getChildAt(1).isEnabled());
        assertTrue(controls.getChildAt(3).isEnabled());
        return ((TextView) controls.getChildAt(4)).getText().toString();
    }

    @Test public void bothModesEchoFiveTimesAndKeepMarker() {
        String marker = installB();
        assertNotNull(marker);
        String result = run(marker, 4);
        assertTrue(result, result.contains("10 次响应均正确"));
        assertEquals(5, client.actions);
        assertEquals(5, client.explicit);
        assertEquals(10, client.unbinds);
        assertEquals(10, state.getInt("received", 0));
        assertEquals(marker, installB());
    }

    @Test public void unavailableDoesNotLeaveUiBusy() {
        String result = run(null, 1);
        assertTrue(result, result.contains("两次均不可用"));
        assertEquals(2, client.unbinds);
    }

    @Test public void markerRequestsAsciiFromKeyboard() {
        EditText field = (EditText) controls.getChildAt(2);
        EditorInfo info = new EditorInfo();
        assertNotNull(field.onCreateInputConnection(info));
        assertTrue((info.imeOptions & EditorInfo.IME_FLAG_FORCE_ASCII) != 0);
    }

    @Test public void convertedMarkerDoesNotBindAndCanBeCorrected() {
        String marker = installB();
        assertEquals("", run("中文输入法456", 1));
        assertTrue(((EditText) controls.getChildAt(2)).getError().toString().contains("英文键盘"));
        assertEquals(0, client.actions + client.explicit);
        assertEquals(0, state.getInt("received", 0));
        assertTrue(run(marker, 4).contains("10 次响应均正确"));
        assertEquals(10, state.getInt("received", 0));
    }

    @Test public void validReplyWithMissingPackageStopsAfterOneAttempt() {
        String marker = installB();
        shadowOf(client.getPackageManager()).removePackage(B);
        String result = run(marker, 4);
        assertTrue(result, result.contains("无包 · 已解析 · 响应正确但查询不一致"));
        assertEquals(1, state.getInt("received", 0));
        assertEquals(1, client.actions);
        assertEquals(0, client.explicit);
        assertEquals(1, client.unbinds);
    }

    @Test public void wrongMarkerStopsImmediately() {
        String actual = installB();
        String wrong = (actual.startsWith("0") ? "1" : "0") + actual.substring(1);
        assertTrue(run(wrong, 1).contains("空间标记不符"));
        assertEquals(1, client.unbinds);
    }

    @Test public void missingNonceIsNotSuccess() {
        String marker = installB();
        client.endpoint = new Messenger(new Handler(Looper.getMainLooper(), request -> {
            Message reply = Message.obtain();
            reply.what = 1;
            reply.getData().putString("marker", marker);
            try {
                request.replyTo.send(reply);
            } catch (RemoteException e) {
                throw new AssertionError(e);
            }
            return true;
        })).getBinder();
        assertTrue(run(marker, 1).contains("随机数不符"));
        assertEquals(1, client.unbinds);
    }

    @Test public void timeoutAndNullBindingAreDistinctFromRejection() {
        String marker = installB();
        client.silent = true;
        assertTrue(run(marker, 10).contains("超时"));
        client.silent = false;
        client.endpoint = null;
        assertTrue(run(marker, 1).contains("空绑定"));
        assertEquals(2, client.unbinds);
    }
}
