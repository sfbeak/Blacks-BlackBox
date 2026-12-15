package org.litespace.probe.service;

import android.app.Service;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.Message;
import android.os.Messenger;
import android.os.RemoteException;

public class EchoService extends Service {
    private final Messenger endpoint = new Messenger(new Handler(Looper.getMainLooper(), this::echo));

    @Override public IBinder onBind(Intent intent) {
        return endpoint.getBinder();
    }

    private boolean echo(Message request) {
        if (request.what != 1 || request.replyTo == null || !request.getData().containsKey("nonce")) {
            return false;
        }
        SharedPreferences state = getSharedPreferences("probe", MODE_PRIVATE);
        boolean recorded = state.edit().putInt("received", state.getInt("received", 0) + 1).commit();
        Message reply = Message.obtain();
        reply.what = recorded ? 1 : 2;
        Bundle data = new Bundle();
        data.putLong("nonce", request.getData().getLong("nonce"));
        data.putString("marker", state.getString("marker", null));
        reply.setData(data);
        try {
            request.replyTo.send(reply);
        } catch (RemoteException ignored) {
            // The client may have closed after its deadline.
        }
        return true;
    }
}
