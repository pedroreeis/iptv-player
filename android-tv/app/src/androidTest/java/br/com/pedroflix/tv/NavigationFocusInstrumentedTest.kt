package br.com.pedroflix.tv

import androidx.activity.compose.setContent
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import br.com.pedroflix.tv.core.security.CredentialCipher
import br.com.pedroflix.tv.data.local.ContentEntity
import br.com.pedroflix.tv.data.local.PedroflixDatabase
import br.com.pedroflix.tv.data.local.SourceEntity
import br.com.pedroflix.tv.data.repository.IptvRepository
import br.com.pedroflix.tv.ui.MainViewModel
import br.com.pedroflix.tv.ui.PedroflixApp
import br.com.pedroflix.tv.ui.PedroflixTheme
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NavigationFocusInstrumentedTest {
    @get:Rule val composeRule = createAndroidComposeRule<MainActivity>()

    @Test fun settings_navigation_is_focusable_and_opens_from_remote_confirm() {
        composeRule.onNodeWithContentDescription("Navegar para Configurações")
            .requestFocus()
            .assertIsFocused()
            .performClick()

        composeRule.onNodeWithText("Preferências e fontes IPTV em um único lugar.").assertIsDisplayed()
    }

    @OptIn(ExperimentalTestApi::class)
    @Test fun top_navigation_moves_predictably_with_dpad() {
        composeRule.onNodeWithContentDescription("Navegar para Início")
            .requestFocus()
            .assertIsFocused()
            .performKeyInput { pressKey(Key.DirectionRight) }

        composeRule.onNodeWithContentDescription("Navegar para Filmes").assertIsFocused()
    }

    @OptIn(ExperimentalTestApi::class)
    @Test fun dpad_down_moves_from_navigation_to_featured_action() {
        composeRule.onNodeWithContentDescription("Navegar para Início")
            .requestFocus()
            .assertIsFocused()
            .performKeyInput { pressKey(Key.DirectionDown) }

        composeRule.onNodeWithContentDescription("Ação do destaque").assertIsFocused()
    }

    @OptIn(ExperimentalTestApi::class)
    @Test fun dpad_down_moves_from_featured_action_to_first_catalog_card() {
        installDeterministicMovieCatalog()

        composeRule.onNodeWithContentDescription("Navegar para Início")
            .requestFocus()
            .performKeyInput { pressKey(Key.DirectionDown) }

        composeRule.onNodeWithContentDescription("Ação do destaque")
            .assertIsFocused()
            .performKeyInput { pressKey(Key.DirectionDown) }

        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText(TEST_MOVIE_TITLE, useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithContentDescription("Conteúdo: $TEST_MOVIE_TITLE")
            .assertIsDisplayed()
            .assertIsFocused()
    }

    private fun installDeterministicMovieCatalog() {
        val context = composeRule.activity.applicationContext
        val database = Room.inMemoryDatabaseBuilder(context, PedroflixDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val sourceId = runBlocking {
            database.sourceDao().insert(
                SourceEntity(
                    name = "Fonte de teste de foco",
                    type = "M3U",
                    url = "https://example.invalid/focus-test.m3u"
                )
            )
        }
        runBlocking {
            database.contentDao().insertAll(
                listOf(
                    ContentEntity(
                        sourceId = sourceId,
                        contentId = "focus-test-movie",
                        type = "MOVIE",
                        title = TEST_MOVIE_TITLE,
                        normalizedTitle = TEST_MOVIE_TITLE.lowercase(),
                        streamUrl = "https://example.invalid/focus-test.mp4",
                        category = "Testes de foco",
                        description = "Conteúdo local e determinístico usado somente pelo teste instrumentado."
                    )
                )
            )
        }

        val repository = IptvRepository(
            context = context,
            sourceDao = database.sourceDao(),
            contentDao = database.contentDao(),
            historyDao = database.historyDao(),
            epgDao = database.epgDao(),
            cipher = CredentialCipher()
        )
        val application = composeRule.activity.application as PedroflixApplication
        val viewModel = MainViewModel(repository, application.settings)
        composeRule.activity.runOnUiThread {
            composeRule.activity.setContent {
                PedroflixTheme { PedroflixApp(viewModel) }
            }
        }

        composeRule.waitUntil(timeoutMillis = 10_000) {
            composeRule.onAllNodesWithText("Filmes em destaque", useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
    }

    private companion object {
        const val TEST_MOVIE_TITLE = "Filme de teste para foco"
    }
}
