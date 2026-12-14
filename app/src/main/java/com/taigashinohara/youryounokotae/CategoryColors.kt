package com.taigashinohara.youryounokotae

/**
 * The fixed category accents (v0.15, the user's on-device request:
 * "a little more color, so it is easier to read").
 *
 * On the user's device, Dynamic Color washed every M3 role into a
 * single beige family — the wallpaper palette is one hue, so
 * role-based color stopped telling one kind of file from another.
 * These accents therefore live OUTSIDE the theme: they are plain
 * color resources (values / values-night), never theme attributes,
 * so Dynamic Colors' runtime overlay cannot repaint them. Each
 * category owns exactly one hue, used in exactly two places:
 *
 *  - the kind chip on candidate and preview cards (fill), and
 *  - the small dot at the head of the Detail category row,
 *
 * so a kind reads as the same color from the row into its cards.
 * The hues are calm mid-tones, and every fill/ink pair is
 * contrast-checked (see colors.xml). Meaning never rides on the
 * color alone: the kind label is always printed on the chip and
 * the category name always sits next to the dot — the color is a
 * second, faster channel, not the only one (DESIGN_A_M3.md,
 * 色の性格「固定の差し色」).
 *
 * This object is a pure category → resource mapping so the tests
 * can pin the assignment (every category covered, every hue its
 * own) without a device.
 */
object CategoryColors {

    /** Fill color resource for [category]'s kind chip and row dot. */
    fun fillRes(category: CandidateCategory): Int = when (category) {
        CandidateCategory.INSTALLER -> R.color.cat_installer
        CandidateCategory.SCREENSHOT -> R.color.cat_screenshot
        CandidateCategory.OLD_DOWNLOAD -> R.color.cat_old_download
        CandidateCategory.LARGE_VIDEO -> R.color.cat_large_video
        CandidateCategory.LARGE_PHOTO -> R.color.cat_large_photo
        CandidateCategory.DUPLICATE -> R.color.cat_duplicate
        CandidateCategory.DOCUMENT -> R.color.cat_document
        CandidateCategory.ARCHIVE -> R.color.cat_archive
        CandidateCategory.OTHER_FILE -> R.color.cat_other_file
        CandidateCategory.SCREEN_RECORDING -> R.color.cat_screen_recording
        CandidateCategory.MESSENGER_MEDIA -> R.color.cat_messenger_media
        CandidateCategory.LEFTOVER -> R.color.cat_leftover
    }

    /** Ink color resource for text drawn on [fillRes]'s color. */
    fun onFillRes(category: CandidateCategory): Int = when (category) {
        CandidateCategory.INSTALLER -> R.color.cat_on_installer
        CandidateCategory.SCREENSHOT -> R.color.cat_on_screenshot
        CandidateCategory.OLD_DOWNLOAD -> R.color.cat_on_old_download
        CandidateCategory.LARGE_VIDEO -> R.color.cat_on_large_video
        CandidateCategory.LARGE_PHOTO -> R.color.cat_on_large_photo
        CandidateCategory.DUPLICATE -> R.color.cat_on_duplicate
        CandidateCategory.DOCUMENT -> R.color.cat_on_document
        CandidateCategory.ARCHIVE -> R.color.cat_on_archive
        CandidateCategory.OTHER_FILE -> R.color.cat_on_other_file
        CandidateCategory.SCREEN_RECORDING -> R.color.cat_on_screen_recording
        CandidateCategory.MESSENGER_MEDIA -> R.color.cat_on_messenger_media
        CandidateCategory.LEFTOVER -> R.color.cat_on_leftover
    }
}
