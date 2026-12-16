package com.thangkieu.purrlook

import com.thangkieu.purrlook.core.Access
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AccessTest {
    private val pkg = "com.thangkieu.purrlook"
    private val cls = "com.thangkieu.purrlook.lock.LockService"

    @Test fun findsTheServiceByFullOrShortName() {
        assertTrue(Access.isOn("other/x.Y:$pkg/$cls", pkg, cls))
        assertTrue(Access.isOn("$pkg/.lock.LockService", pkg, cls))
    }

    @Test fun offWhenMissingOrEmpty() {
        assertFalse(Access.isOn(null, pkg, cls))
        assertFalse(Access.isOn("", pkg, cls))
        assertFalse(Access.isOn("other.app/other.app.Service", pkg, cls))
        assertFalse(Access.isOn("$pkg/$pkg.OtherService", pkg, cls))
    }
}
