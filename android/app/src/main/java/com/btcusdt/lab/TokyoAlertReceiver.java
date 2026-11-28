package com.btcusdt.lab;
import android.content.*;
public final class TokyoAlertReceiver extends BroadcastReceiver {
 @Override public void onReceive(Context context,Intent intent){if("com.btcusdt.lab.TOKYO_WEEKEND_FLAT".equals(intent.getAction()))new TokyoAlerts(context).weekendReminder();TokyoAlertJob.schedule(context);TokyoAlertJob.enqueue(context);}
}
