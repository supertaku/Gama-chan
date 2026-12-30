package com.supertaku.gamachan.lock

import android.app.Activity
import android.content.Context
import android.content.Intent

/** Stands in for the phone's screen lock. The test reads what was asked and answers it. */
class FakePhoneLock : PhoneLock {
    var set = true
    var broken = false
    val questions = mutableListOf<String>()
    val answers = mutableListOf<(Boolean) -> Unit>()

    override fun isSet(context: Context) = set

    override fun ask(activity: Activity, title: String, credential: (Intent) -> Unit, answer: (Boolean) -> Unit) {
        if (broken) throw IllegalStateException("No question")
        questions += title
        answers += answer
    }

    /** Answers the latest question. */
    fun answer(passed: Boolean) = answers.last().invoke(passed)
}
