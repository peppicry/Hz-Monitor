package dev.rodrigo.hzmonitor

import android.content.pm.PackageManager
import android.os.Binder
import android.os.IBinder
import android.os.Parcel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Test
import rikka.shizuku.Shizuku

class ShizukuAuthorizationTest {
    @Test fun readsCurrentPermissionAndDetectsMissingAuthorizationMethods() {
        assertNull(Shizuku.getBinder())
        val backend = AuthorizationBinder(granted = true)
        try {
            Shizuku.onBinderReceived(backend, "dev.rodrigo.hzmonitor")
            assertEquals(PackageManager.PERMISSION_GRANTED, Shizuku.checkSelfPermission())
            backend.granted = false
            assertEquals(PackageManager.PERMISSION_DENIED, Shizuku.checkSelfPermission())
            assertFalse(Shizuku.shouldShowRequestPermissionRationale())
            Shizuku.requestPermission(42)
            assertEquals(42, backend.lastRequest)

            val replacement = AuthorizationBinder(granted = null)
            Shizuku.onBinderReceived(replacement, "dev.rodrigo.hzmonitor")
            backend.deathCallback.binderDied()
            assertSame(replacement, Shizuku.getBinder())
            assertThrows(UnsupportedOperationException::class.java) { Shizuku.checkSelfPermission() }
            assertThrows(UnsupportedOperationException::class.java) { Shizuku.requestPermission(42) }
        } finally {
            Shizuku.onBinderReceived(null, null)
        }
    }

    private class AuthorizationBinder(var granted: Boolean?) : Binder() {
        var lastRequest = -1
        lateinit var deathCallback: IBinder.DeathRecipient

        override fun linkToDeath(recipient: IBinder.DeathRecipient, flags: Int) {
            deathCallback = recipient
        }

        override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
            val offset = code - IBinder.FIRST_CALL_TRANSACTION
            if (offset != 17 && (granted == null || offset !in 14..16)) {
                return super.onTransact(code, data, reply, flags)
            }
            data.enforceInterface("moe.shizuku.server.IShizukuService")
            val response = requireNotNull(reply)
            response.writeNoException()
            when (offset) {
                14 -> lastRequest = data.readInt()
                15 -> response.writeInt(if (granted == true) 1 else 0)
                16 -> response.writeInt(0)
            }
            return true
        }
    }
}
