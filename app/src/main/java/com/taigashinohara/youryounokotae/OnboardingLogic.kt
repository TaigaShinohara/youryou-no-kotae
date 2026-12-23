package com.taigashinohara.youryounokotae

import android.os.Bundle

/** What the person says troubles them most. Two real situations and
 *  one way out; the answer changes the words and order that follow. */
enum class Worry {
    FEAR, EFFORT, UNSURE;

    companion object {
        fun from(name: String?): Worry? = entries.firstOrNull { it.name == name }
    }
}

/** One claim each (docs/ONBOARDING_v1.md). */
enum class IntroPage {
    HOOK, CHOICE, MATCH, IDENTITY, RESTORE, OMAKASE,
    STEP_SCAN, STEP_LOOK, STEP_TRASH, TRY, RESULT, FUTURE, PERMISSION, START,
}

/** Where the person is, and what they have answered and done. */
data class OnboardingState(
    var page: Int = 0,
    var worry: Worry? = null,
    var tried: Boolean = false,
) {
    fun toBundle() = Bundle().apply {
        putInt("page", page)
        putString("worry", worry?.name)
        putBoolean("tried", tried)
    }

    companion object {
        fun from(bundle: Bundle) = OnboardingState(
            bundle.getInt("page"),
            Worry.from(bundle.getString("worry")),
            bundle.getBoolean("tried"),
        )
    }
}

object OnboardingLogic {
    const val MAX_DOTS = 5

    /** The value that answers the chosen trouble comes first. */
    fun pages(worry: Worry?): List<IntroPage> {
        val all = IntroPage.entries
        if (worry != Worry.EFFORT) return all
        return all.map {
            when (it) {
                IntroPage.RESTORE -> IntroPage.OMAKASE
                IntroPage.OMAKASE -> IntroPage.RESTORE
                else -> it
            }
        }
    }

    /** How many pages can be reached now. A page that waits for an
     *  answer is the last one until it is answered, so a swipe can
     *  never land on a result that has nothing to say. */
    fun reachable(worry: Worry?, tried: Boolean, permitted: Boolean): Int {
        val gate = when {
            worry == null -> IntroPage.CHOICE
            !tried -> IntroPage.TRY
            !permitted -> IntroPage.PERMISSION
            else -> IntroPage.START
        }
        return gate.ordinal + 1
    }

    /** First dot of the five on show: the current one sits in the
     *  middle, except near either end. [position] may be between pages. */
    fun dotWindowStart(position: Float, total: Int): Float =
        (position - 2f).coerceIn(0f, (total - MAX_DOTS).coerceAtLeast(0).toFloat())

    /** The next line of praise, never the one just used. */
    fun nextPraise(last: Int, count: Int): Int = (last + 1) % count

    /** Someone tired of choosing sees the largest items first. */
    fun firstSort(worry: Worry?): DetailSort =
        if (worry == Worry.EFFORT) DetailSort.SIZE_DESC else DetailSort.DEFAULT
}
