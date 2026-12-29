package top.shotaro.keel

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MailClientNavigationTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun accountFormAppearsOnlyAfterPressingAddAccount() {
        composeRule.onNodeWithText("設定").performClick()
        composeRule.onNodeWithText("アカウント").performClick()
        composeRule.onNodeWithText("アカウントを追加").assertIsDisplayed()
        composeRule.onAllNodesWithText("メールアドレス").assertCountEquals(0)
        composeRule.onNodeWithText("アカウントを追加").performClick()
        composeRule.onNodeWithText("メールアドレス").assertIsDisplayed()
    }

    @Test
    fun opensComposeAndReturnsToThePreviousScreenWithSystemBack() {
        composeRule.onNodeWithContentDescription("メールを検索").performClick()
        composeRule.onNodeWithText("メールを検索").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("検索を閉じる").performClick()

        composeRule.onRoot().performTouchInput {
            swipeRight(startX = 1f, endX = width * 0.8f)
        }
        composeRule.onNodeWithText("フォルダー").assertIsDisplayed()
        composeRule.onAllNodesWithText("受信トレイ")[0].performClick()

        composeRule.onNodeWithContentDescription("メールを作成").performClick()
        composeRule.onNodeWithText("新規メール").assertIsDisplayed()

        composeRule.runOnUiThread {
            composeRule.activity.onBackPressedDispatcher.onBackPressed()
        }
        composeRule.onNodeWithContentDescription("メールを検索").performClick()
        composeRule.onNodeWithText("メールを検索").assertIsDisplayed()

        composeRule.onNodeWithText("設定").performClick()
        composeRule.onNodeWithText("アカウント").assertIsDisplayed()
        composeRule.onNodeWithText("一般").performClick()
        composeRule.onNodeWithText("外観").performClick()
        composeRule.onNodeWithText("外観設定").assertIsDisplayed()
        composeRule.runOnUiThread {
            composeRule.activity.onBackPressedDispatcher.onBackPressed()
        }
        composeRule.onNodeWithText("一般").performClick()
        composeRule.onNodeWithText("メールの送信").performClick()
        composeRule.onNodeWithText("返信元を受信メールのToに合わせる").assertIsDisplayed()
        composeRule.runOnUiThread {
            composeRule.activity.onBackPressedDispatcher.onBackPressed()
        }
        composeRule.waitForIdle()
        composeRule.runOnUiThread {
            composeRule.activity.onBackPressedDispatcher.onBackPressed()
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("メールを検索").performClick()
        composeRule.onNodeWithText("メールを検索").assertIsDisplayed()
    }
}
