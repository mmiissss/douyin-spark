package com.spark.douyin;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

/**
 * 开机后尝试恢复前台服务。
 * 部分厂商会限制开机自启，失败时手动打开 App 即可。
 */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || !Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())) {
            return;
        }
        try {
            Intent service = new Intent(context, SparkService.class);
            if (Build.VERSION.SDK_INT >= 26) {
                context.startForegroundService(service);
            } else {
                context.startService(service);
            }
            Util.log(context, "开机自启：尝试启动服务");
        } catch (Exception e) {
            Util.log(context, "开机自启失败：" + e.getMessage());
        }
    }
}
