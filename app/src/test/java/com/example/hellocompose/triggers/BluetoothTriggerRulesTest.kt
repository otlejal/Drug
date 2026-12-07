package com.example.hellocompose.triggers

import com.example.hellocompose.data.JarvisSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class BluetoothTriggerRulesTest {

    private val noon: Long = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 12)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    private fun settings(
        bluetooth: Boolean = true,
        car: Boolean = false,
        nameFilter: String = ""
    ) = JarvisSettings(
        triggersEnabled = true,
        triggerBluetooth = bluetooth,
        triggerBluetoothName = nameFilter,
        triggerCar = car,
        quietHoursEnabled = false
    )

    @Test
    fun emptyFilterMatchesAnyDevice() {
        assertTrue(BluetoothTriggerRules.matchesName("", "Car Audio"))
        assertTrue(BluetoothTriggerRules.matchesName("   ", "Наушники"))
    }

    @Test
    fun filterMatchesPartOfNameIgnoringCase() {
        assertTrue(BluetoothTriggerRules.matchesName("машин", "Машина BMW"))
        assertTrue(BluetoothTriggerRules.matchesName("CAR", "my car audio"))
        assertFalse(BluetoothTriggerRules.matchesName("машин", "Наушники"))
    }

    @Test
    fun bluetoothCandidateRequiresEnabledRule() {
        assertNull(BluetoothTriggerRules.bluetoothCandidate(settings(bluetooth = false), "Наушники", noon))

        val candidate = BluetoothTriggerRules.bluetoothCandidate(settings(), "Наушники", noon)
        assertNotNull(candidate)
        assertEquals("Подключено: Наушники", candidate!!.title)
        assertEquals("bluetooth:наушники", candidate.key)
        assertEquals(BluetoothTriggerRules.BLUETOOTH_COOLDOWN_MS, candidate.cooldownMs)
    }

    @Test
    fun nameFilterSkipsOtherDevices() {
        val filtered = settings(nameFilter = "машина")
        assertNull(BluetoothTriggerRules.bluetoothCandidate(filtered, "Наушники", noon))
        assertNotNull(BluetoothTriggerRules.bluetoothCandidate(filtered, "Машина", noon))
    }

    @Test
    fun carCandidateRequiresCarRuleAndUsesOneKey() {
        assertNull(BluetoothTriggerRules.carCandidate(settings(car = false), "Car Audio", noon))

        val candidate = BluetoothTriggerRules.carCandidate(settings(car = true), "Car Audio", noon)
        assertNotNull(candidate)
        assertEquals("car", candidate!!.key)
        assertEquals("Вы в машине", candidate.title)
        assertTrue(candidate.body.contains("Car Audio"))
        assertEquals(BluetoothTriggerRules.CAR_COOLDOWN_MS, candidate.cooldownMs)
    }

    @Test
    fun quietHoursBlockBothTriggers() {
        val quiet = settings(car = true).copy(
            quietHoursEnabled = true,
            quietStartMinute = 23 * 60,
            quietEndMinute = 8 * 60
        )
        val night = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 2)
            set(Calendar.MINUTE, 0)
        }.timeInMillis

        assertFalse(BluetoothTriggerRules.allowed(quiet, night))
        assertNull(BluetoothTriggerRules.bluetoothCandidate(quiet, "Наушники", night))
        assertNull(BluetoothTriggerRules.carCandidate(quiet, "Car Audio", night))
    }

    @Test
    fun disabledTriggersNeverFire() {
        val off = JarvisSettings(triggersEnabled = false, triggerBluetooth = true, triggerCar = true)
        assertNull(BluetoothTriggerRules.bluetoothCandidate(off, "Наушники", noon))
        assertNull(BluetoothTriggerRules.carCandidate(off, "Car Audio", noon))
    }
}
