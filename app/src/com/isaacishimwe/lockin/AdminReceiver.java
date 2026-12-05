package com.isaacishimwe.lockin;

import android.app.admin.DeviceAdminReceiver;
import android.content.Context;
import android.content.Intent;

/**
 * Uninstall protection. While this is on, Android won't uninstall Lock In until it is switched off.
 * It asks for no powers over the phone (see res/xml/device_admin.xml): it can't wipe, lock or read anything.
 */
public final class AdminReceiver extends DeviceAdminReceiver {
    @Override
    public CharSequence onDisableRequested(Context context, Intent intent) {
        return "If you switch this off, Lock In can be uninstalled and your lock can be skipped.";
    }
}
