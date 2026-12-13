package com.patest.playpause;

import android.service.notification.NotificationListenerService;

/**
 * 只为拿到「通知使用权」用的空监听服务，系统授权后本应用才有权读取活跃媒体会话。
 */
public class NL extends NotificationListenerService {
}
