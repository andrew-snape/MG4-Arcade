package com.saicmotor.service.vehicle

import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Binder
import android.os.IBinder
import android.os.Parcel

/** 1 P, 2 R, 3 N, 4 D. 0 = "no answer", -1 = the read hangs for a minute. */
@Volatile private var gear = 1

/** adb shell am broadcast -n com.saicmotor.service.vehicle/.GearReceiver --ei gear 4 */
class GearReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) { gear = intent.getIntExtra("gear", 1) }
}

class FakeHub : Service() {
    private val condition = object : Binder() {
        override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
            if (code != 5) return super.onTransact(code, data, reply, flags)
            data.enforceInterface("com.saicmotor.sdk.vehiclesettings.IVehicleConditionService")
            if (gear == -1) Thread.sleep(60_000)
            reply?.writeNoException(); reply?.writeInt(gear)
            return true
        }
    }
    private val hub = object : Binder() {
        override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
            if (code != 1) return super.onTransact(code, data, reply, flags)
            data.enforceInterface("com.saicmotor.sdk.vehiclesettings.IHubService")
            check(data.readString() == "vehiclecondition")
            reply?.writeNoException(); reply?.writeStrongBinder(condition)
            return true
        }
    }
    override fun onBind(intent: Intent?): IBinder = hub
}
