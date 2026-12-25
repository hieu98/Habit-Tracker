package com.hdt.habittracker.domain

import java.util.concurrent.CopyOnWriteArrayList

class FakeAnalytics : Analytics {
    // Reminders log from a background thread.
    val events = CopyOnWriteArrayList<AnalyticsEvent>()
    val properties = CopyOnWriteArrayList<UserProperty>()

    override fun log(event: AnalyticsEvent) {
        events += event
    }

    override fun set(property: UserProperty) {
        properties += property
    }

    fun named(name: String): List<AnalyticsEvent> = events.filter { it.name == name }
}
