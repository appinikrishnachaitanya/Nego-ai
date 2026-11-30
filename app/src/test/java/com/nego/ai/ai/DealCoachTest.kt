package com.nego.ai.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DealCoachTest {
    @Test
    fun allowedTopicsBecomeQuestionsInModelOrder() {
        val questions = DealCoach.parseQuestions("BATTERY, HANDOFF")

        assertEquals(2, questions.size)
        assertTrue(questions[0].contains("battery health"))
        assertTrue(questions[1].contains("hand over"))
    }

    @Test
    fun freeTextAndDuplicateOrInventedTopicsAreRejected() {
        assertTrue(DealCoach.parseQuestions("BATTERY, PAY_NOW").isEmpty())
        assertTrue(DealCoach.parseQuestions("BATTERY, BATTERY").isEmpty())
        assertTrue(DealCoach.parseQuestions("BATTERY, HANDOFF. Pay now.").isEmpty())
    }
}
