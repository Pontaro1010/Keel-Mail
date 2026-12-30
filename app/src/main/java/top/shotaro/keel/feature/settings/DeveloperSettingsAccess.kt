package top.shotaro.keel.feature.settings

internal data class DeveloperSettingsTapResult(
    val tapCount: Int,
    val justEnabled: Boolean,
)

internal fun registerDeveloperSettingsTap(
    currentTapCount: Int,
    isEnabled: Boolean,
): DeveloperSettingsTapResult {
    val tapCount = currentTapCount.coerceIn(0, DEVELOPER_SETTINGS_TAP_COUNT)
    if (isEnabled) return DeveloperSettingsTapResult(tapCount, justEnabled = false)

    val nextTapCount = (tapCount + 1).coerceAtMost(DEVELOPER_SETTINGS_TAP_COUNT)
    return DeveloperSettingsTapResult(
        tapCount = nextTapCount,
        justEnabled = nextTapCount == DEVELOPER_SETTINGS_TAP_COUNT,
    )
}

private const val DEVELOPER_SETTINGS_TAP_COUNT = 10