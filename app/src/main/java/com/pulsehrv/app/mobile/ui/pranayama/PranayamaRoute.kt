package com.pulsehrv.app.mobile.ui.pranayama

import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.*
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.ui.Modifier
import com.pulsehrv.app.mobile.HealthColors
import com.pulsehrv.app.mobile.pranayama.Mudra
import com.pulsehrv.app.mobile.pranayama.MudraCatalog
import com.pulsehrv.app.mobile.pranayama.PracticeSection
import com.pulsehrv.app.mobile.pranayama.PranayamaCatalog
import com.pulsehrv.app.mobile.pranayama.PranayamaRecommender
import com.pulsehrv.app.mobile.pranayama.SessionConfig

/** A breathing page open over the tabs. */
sealed interface PranayamaRoute {
    data class Extra(val kind: BreathingExtra) : PranayamaRoute
    data class Setup(val practiceId: String, val mudraId: String? = null) : PranayamaRoute
    data class Pacer(val config: SessionConfig, val mudras: List<Mudra>, val startMudra: Int) : PranayamaRoute
    /** Every exercise, or only those of [section]. */
    data class Exercises(val section: PracticeSection? = null) : PranayamaRoute
    data class Exercise(val practiceId: String) : PranayamaRoute
    /** The 31 mudras; with [forPractice], "Use" goes back to that practice's setup. */
    data class Mudras(val forPractice: String? = null) : PranayamaRoute
    data class MudraPage(val mudraId: String, val forPractice: String? = null) : PranayamaRoute
    data object MyPractice : PranayamaRoute
}

/** The breathing pages as a pile: opening adds a page, Back takes the top one off. */
@Composable
fun PranayamaPages(pages: List<PranayamaRoute>, onPages: (List<PranayamaRoute>) -> Unit, onCheckHrv: () -> Unit) {
    fun open(r: PranayamaRoute) = onPages(pages + r)
    fun back() = onPages(pages.dropLast(1))
    val route = pages.lastOrNull() ?: return
    val page = Modifier.fillMaxSize().background(HealthColors.background).statusBarsPadding().navigationBarsPadding()
    if (route !is PranayamaRoute.Pacer) BackHandler { back() }
    // Every page in the pile keeps its scroll place, so Back returns to where the owner was. A page taken off forgets it.
    val places = rememberSaveableStateHolder()
    val keys = pages.mapIndexed { i, r -> "$i:${if (r is PranayamaRoute.Pacer) "live" else r.toString()}" }
    var before by remember { mutableStateOf(keys) }
    LaunchedEffect(keys) { (before - keys.toSet()).forEach(places::removeState); before = keys }
    Box(Modifier.fillMaxSize().background(HealthColors.background)) { places.SaveableStateProvider(keys.last()) {
        when (route) {
            is PranayamaRoute.Extra -> Box(page) { BreathingExtraScreen(route.kind, onBack = ::back, onStartPractice = {
                // The test has fixed timings, so it skips the setup page.
                open(if (it == PranayamaCatalog.PACE_TEST) PranayamaRoute.Pacer(SessionConfig(PranayamaCatalog.paceTest), emptyList(), 0) else PranayamaRoute.Setup(it))
            }) }
            is PranayamaRoute.Setup -> PranayamaSetupScreen(route.practiceId, route.mudraId, onBack = ::back,
                onInfo = { open(PranayamaRoute.Exercise(route.practiceId)) },
                onStart = { c, m, i -> open(PranayamaRoute.Pacer(c, m, i)) })
            // Leaving a finished practice goes back to the tab, not to its setup page.
            is PranayamaRoute.Pacer -> PranayamaPacerScreen(route.config, route.mudras, route.startMudra,
                onClose = { onPages(emptyList()) }, onCheckHrv = { onPages(emptyList()); onCheckHrv() }, onBack = ::back)
            is PranayamaRoute.Exercises -> ExercisesScreen(page, route.section, ::back) { open(PranayamaRoute.Exercise(it)) }
            is PranayamaRoute.Exercise -> PracticeRoute(page, route.practiceId, ::back, ::open)
            is PranayamaRoute.Mudras -> MudrasScreen(page, ::back) { open(PranayamaRoute.MudraPage(it, route.forPractice)) }
            is PranayamaRoute.MudraPage -> MudraInfoScreen(page, route.mudraId, ::back) { mudra ->
                val target = PranayamaRoute.Setup(route.forPractice ?: practiceFor(mudra), mudra)
                // Drop the mudra pages and the setup they came from.
                onPages(pages.dropLastWhile { it is PranayamaRoute.MudraPage || it is PranayamaRoute.Mudras || it is PranayamaRoute.Setup } + target)
            }
            PranayamaRoute.MyPractice -> MyPracticeScreen(page, ::back, onOpen = { open(PranayamaRoute.Exercise(it)) }, onExtra = { open(PranayamaRoute.Extra(it)) })
        }
    } }
}

/** Start begins with the saved settings; a practice with a caution or a consent goes through the setup page. */
@Composable
private fun PracticeRoute(modifier: Modifier, practiceId: String, onBack: () -> Unit, open: (PranayamaRoute) -> Unit) {
    val setup: PranayamaSetupViewModel = androidx.lifecycle.viewmodel.compose.viewModel(factory = PranayamaSetupViewModel.Factory)
    LaunchedEffect(practiceId) { setup.load(practiceId) }
    val loaded by setup.state.collectAsState()
    ExerciseInfoScreen(modifier, practiceId, onBack, onSettings = { open(PranayamaRoute.Setup(practiceId)) },
        measureHrv = loaded?.takeIf { it.practice.id == practiceId }?.config?.measureHrv, onMeasureHrv = setup::setMeasureHrv, onStart = {
        val s = setup.state.value?.takeIf { it.practice.id == practiceId }
        if (s == null || s.practice.advanced || s.caution != null) open(PranayamaRoute.Setup(practiceId))
        else { setup.rememberCurrent(); open(PranayamaRoute.Pacer(s.config, s.mudras, s.selectedMudra)) }
    })
}

/** The gentle practice that suits a mudra best, for "Use in a practice". */
internal fun practiceFor(mudraId: String): String {
    val m = MudraCatalog.byId(mudraId) ?: return "calm_six"
    if (m.id == MudraCatalog.VISHNU) return "anulom_vilom"
    val open = PranayamaRecommender.Input(hour = 12)
    return PranayamaCatalog.all.filter { !it.advanced && it.id != PranayamaCatalog.SUDARSHAN_KRIYA && !it.hasLongHold && PranayamaRecommender.allowed(it, open) }
        .maxByOrNull { p -> p.tags.sumOf { m.tagWeights[it] ?: 0.0 } }?.id ?: "calm_six"
}
