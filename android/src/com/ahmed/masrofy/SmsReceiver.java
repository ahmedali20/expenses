package com.ahmed.masrofy;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.provider.Telephony;
import android.telephony.SmsMessage;

/** Detects spending SMS on the device and turns them into pending prompts. */
public class SmsReceiver extends BroadcastReceiver {
    static final String ACTION_DISMISS = "com.ahmed.masrofy.SMS_DISMISS";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null) return;
        String action = intent.getAction();
        if (ACTION_DISMISS.equals(action)) {
            String id = intent.getStringExtra("id");
            if (id != null) SmsQueue.reject(context, id);
            return;
        }
        if (!Telephony.Sms.Intents.SMS_RECEIVED_ACTION.equals(action)) return;
        if (!SmsQueue.enabled(context)) return;

        SmsMessage[] parts = Telephony.Sms.Intents.getMessagesFromIntent(intent);
        if (parts == null || parts.length == 0) return;
        StringBuilder body = new StringBuilder();
        String sender = null;
        long ts = 0;
        for (SmsMessage m : parts) {
            if (m == null) continue;
            if (sender == null) sender = m.getOriginatingAddress();
            if (ts == 0) ts = m.getTimestampMillis();
            String b = m.getMessageBody();
            if (b != null) body.append(b);
        }
        SmsParser.Draft d = SmsParser.parse(sender, body.toString(), ts);
        if (d == null) return;
        if (SmsQueue.add(context, d)) Notifier.show(context, d);
    }
}
